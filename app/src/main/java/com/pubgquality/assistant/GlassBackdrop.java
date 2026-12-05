package com.pubgquality.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import java.util.WeakHashMap;

/**
 * 共享背景帧（实时版）：每个玻璃组件绘制前把页面真实内容抓成一张小图，
 * 滚动时逐帧跟随（玻璃底永不错位），停下后补一帧带 vibrancy + blur 的精修帧。
 * 管线逐字对齐 Kyant0/AndroidLiquidGlass 的 backdrop：vibrancy（饱和度 1.5）、
 * blur（Stack Blur）、lens（SDF 折射，refractionAmount 取负、色散开启）。
 *
 * <p>采样矩阵：小图 px = 页面 px / (页面宽 / 小图宽)，必须按精确比例换算，
 * 写成整数倍放大采样会全部越界 clamp 到边缘（会导致玻璃底发黑/文字涂抹）。</p>
 */
public final class GlassBackdrop {

    private static final int SCALE = 6; // 1/6 缩采样，配合 Stack Blur ≈ 库的 blur 效果
    private static final long FRAME_NS = 16_000_000L;      // 逐帧实时捕获
    private static final long FULL_FX_GAP_NS = 60_000_000L; // 间隔超过 60ms 才做 vibrancy+blur
    private static final long SETTLE_DELAY_MS = 220L;       // 停手后补精修帧

    private static final WeakHashMap<View, GlassBackdrop> CACHE = new WeakHashMap<>();

    /** 已注册的玻璃组件：页面滚动时逐个 invalidate，强制逐帧重绘（否则 View
     * 体系滚动只平移显示列表，onDraw 不会被调用，玻璃底永远是旧帧）。 */
    private static final WeakHashMap<View, Boolean> GLASS_VIEWS = new WeakHashMap<>();
    private static final WeakHashMap<android.view.ViewTreeObserver, Boolean> OBSERVED_TREES = new WeakHashMap<>();
    private static final android.view.ViewTreeObserver.OnScrollChangedListener SCROLL_LISTENER =
        () -> {
            for (View glass : GLASS_VIEWS.keySet()) {
                glass.invalidate();
            }
        };

    /** 玻璃组件在 onAttachedToWindow 注册，滚动时才会被逐帧刷新。 */
    public static void register(View glassView) {
        GLASS_VIEWS.put(glassView, Boolean.TRUE);
        android.view.ViewTreeObserver vto = glassView.getViewTreeObserver();
        if (vto != null && !OBSERVED_TREES.containsKey(vto)) {
            OBSERVED_TREES.put(vto, Boolean.TRUE);
            vto.addOnScrollChangedListener(SCROLL_LISTENER);
        }
        // 首次抓帧可能赶在页面布局完成前，补两次延迟重绘兜底
        glassView.postDelayed(glassView::invalidate, 300);
        glassView.postDelayed(glassView::invalidate, 900);
    }

    public static void unregister(View glassView) {
        GLASS_VIEWS.remove(glassView);
    }

    /** 正在抓帧：此时组件应退回普通绘制，避免递归。 */
    static boolean capturing;
    private static boolean shaderEnabled;

    private Bitmap captureBitmap;    // 仅 CPU 抓帧使用，可安全复用
    private Bitmap bitmap;          // 已发布的只读快照，GPU 使用期间绝不再改写
    private Bitmap blurWorking;     // 仅 CPU 模糊处理使用
    private Bitmap blurredBitmap;   // 已发布的只读模糊快照
    private boolean blurredIsFast;  // blurredBitmap 当前是未模糊的快速帧
    private long capturedAt;
    private int capturedW;
    private int capturedH;
    private float density = 3f;
    private boolean settleScheduled;
    private final int[] rootLoc = new int[2];
    private final int[] viewLoc = new int[2];
    // RuntimeShader 的 input/uniform 都是可变状态。每个 View 独立持有，
    // 防止多张卡片在显示列表录制时互相覆盖采样区域与尺寸。
    private final WeakHashMap<View, Object> lensShaders = new WeakHashMap<>();
    private final WeakHashMap<View, Object> highlightShaders = new WeakHashMap<>();
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);

    public static GlassBackdrop of(View contentRoot) {
        GlassBackdrop found = CACHE.get(contentRoot);
        if (found == null) {
            found = new GlassBackdrop();
            CACHE.put(contentRoot, found);
        }
        return found;
    }

    /** 设置页关闭折射（需要干净的纯色背景）。 */
    public static boolean isSettings(Context context) {
        android.content.Context c = context;
        while (c instanceof android.content.ContextWrapper) {
            String name = c.getClass().getName();
            if (name.contains("SettingsActivity")) {
                return true;
            }
            c = ((android.content.ContextWrapper) c).getBaseContext();
        }
        return false;
    }

    public static void setShaderEnabled(boolean enabled) {
        shaderEnabled = enabled;
    }

    /** 找 Activity 的内容根（android.R.id.content 下的第一个子 View）。 */
    public static View contentRootOf(View any) {
        View root = any.getRootView();
        View content = root.findViewById(android.R.id.content);
        if (content instanceof android.view.ViewGroup && ((android.view.ViewGroup) content).getChildCount() > 0) {
            return ((android.view.ViewGroup) content).getChildAt(0);
        }
        return content != null ? content : root;
    }

    public static boolean available() {
        return Build.VERSION.SDK_INT >= 33;
    }

    /**
     * 抓一帧（逐帧节流）。快速连续调用（滚动中）只抓原图保证实时对齐；
     * 间隔较长或停手后的补帧才做 vibrancy + blur 精修。返回是否可用。
     */
    public boolean ensure(View contentRoot) {
        return ensure(contentRoot, null);
    }

    /** 抓帧时把自己裁掉，避免玻璃采样到自身导致发灰/发白。 */
    public boolean ensure(View contentRoot, View self) {
        if (contentRoot == null) {
            return false;
        }
        long now = System.nanoTime();
        long gap = now - capturedAt;
        if (bitmap != null && gap < FRAME_NS) {
            return true;
        }
        if (capturing) {
            return bitmap != null;
        }
        int w = contentRoot.getWidth();
        int h = contentRoot.getHeight();
        if (w <= 0 || h <= 0) {
            return false;
        }
        boolean fullFx = bitmap == null || gap >= FULL_FX_GAP_NS;
        try {
            density = contentRoot.getResources().getDisplayMetrics().density;
            int bw = Math.max(8, w / SCALE);
            int bh = Math.max(8, h / SCALE);
            if (captureBitmap == null || captureBitmap.getWidth() != bw || captureBitmap.getHeight() != bh) {
                if (captureBitmap != null) {
                    captureBitmap.recycle();
                }
                captureBitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            }
            capturing = true;
            Canvas canvas = new Canvas(captureBitmap);
            canvas.drawColor(android.graphics.Color.TRANSPARENT, android.graphics.PorterDuff.Mode.CLEAR);
            canvas.scale(bw / (float) w, bh / (float) h);
            // 先铺底色/壁纸兜底，避免透明区域发黑
            android.content.Context ctx = contentRoot.getContext();
            if (ThemeUtil.hasWallpaper(ctx)) {
                Bitmap wp = ThemeUtil.cachedWallpaper(ctx, 900);
                if (wp != null) {
                    android.graphics.Rect src = new android.graphics.Rect(0, 0, wp.getWidth(), wp.getHeight());
                    android.graphics.RectF dst = new android.graphics.RectF(0, 0, w, h);
                    canvas.drawBitmap(wp, src, dst, null);
                }
            } else {
                int bg = 0xFFEDEFF4;
                int id = ctx.getResources().getIdentifier("colorBackground", "attr", ctx.getPackageName());
                android.util.TypedValue tv = new android.util.TypedValue();
                if (id != 0 && ctx.getTheme().resolveAttribute(id, tv, true) && tv.type >= 28) {
                    bg = tv.data;
                }
                canvas.drawColor(bg);
            }
            // 抓页面真实内容，但把自己这块裁掉，避免自采样
            if (self != null && self.getWidth() > 0 && self.getHeight() > 0) {
                int[] rl = new int[2];
                int[] sl = new int[2];
                contentRoot.getLocationInWindow(rl);
                self.getLocationInWindow(sl);
                float left = (sl[0] - rl[0]) * (bw / (float) w);
                float top = (sl[1] - rl[1]) * (bh / (float) h);
                float right = left + self.getWidth() * (bw / (float) w);
                float bottom = top + self.getHeight() * (bh / (float) h);
                canvas.save();
                canvas.clipRect(left, top, right, bottom, android.graphics.Region.Op.DIFFERENCE);
                contentRoot.draw(canvas);
                canvas.restore();
            } else {
                contentRoot.draw(canvas);
            }
            capturedW = w;
            capturedH = h;

            if (fullFx) {
                applyVibrancy(captureBitmap);
                bitmap = captureBitmap.copy(Bitmap.Config.ARGB_8888, false);
                rebuildBlurred();
                blurredIsFast = false;
            } else {
                // 发布只读快照，下一轮只修改 captureBitmap，避免 CPU/GPU 同图竞争。
                bitmap = captureBitmap.copy(Bitmap.Config.ARGB_8888, false);
                blurredIsFast = true;
                scheduleSettle(contentRoot);
            }
            capturedAt = System.nanoTime();
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            capturing = false;
        }
    }

    /** 停手后补一帧精修帧（触发一次重绘，ensure 里 gap 足够大就走完整管线）。 */
    private void scheduleSettle(final View contentRoot) {
        if (settleScheduled) {
            return;
        }
        settleScheduled = true;
        contentRoot.postDelayed(() -> {
            settleScheduled = false;
            capturedAt = 0;
            contentRoot.invalidate();
        }, SETTLE_DELAY_MS);
    }

    /** 库的 vibrancy()：colorControls 饱和度 1.5，矩阵逐字搬运。 */
    private static void applyVibrancy(Bitmap bmp) {
        int w = bmp.getWidth();
        int h = bmp.getHeight();
        int[] px = new int[w * h];
        bmp.getPixels(px, 0, w, 0, 0, w, h);
        // cr=-0.1065 cg=-0.3575 cb=-0.036 cs=1.5
        for (int i = 0; i < px.length; i++) {
            int p = px[i];
            int r = (p >> 16) & 0xFF;
            int g = (p >> 8) & 0xFF;
            int b = p & 0xFF;
            int nr = clamp(1.3935f * r - 0.3575f * g - 0.036f * b);
            int ng = clamp(-0.1065f * r + 1.1425f * g - 0.036f * b);
            int nb = clamp(-0.1065f * r - 0.3575f * g + 1.464f * b);
            px[i] = (p & 0xFF000000) | (nr << 16) | (ng << 8) | nb;
        }
        bmp.setPixels(px, 0, w, 0, 0, w, h);
    }

    private static int clamp(float v) {
        return v < 0 ? 0 : (v > 255 ? 255 : (int) (v + 0.5f));
    }

    /** 库的 blur(8dp)：换算到小图上的 Stack Blur 半径。 */
    private void rebuildBlurred() {
        if (bitmap == null) {
            return;
        }
        if (blurWorking == null
            || blurWorking.getWidth() != bitmap.getWidth()
            || blurWorking.getHeight() != bitmap.getHeight()) {
            if (blurWorking != null) {
                blurWorking.recycle();
            }
            blurWorking = Bitmap.createBitmap(bitmap.getWidth(), bitmap.getHeight(), Bitmap.Config.ARGB_8888);
        }
        new Canvas(blurWorking).drawBitmap(bitmap, 0, 0, null);
        int radius = Math.max(1, Math.round(8f * density / SCALE));
        StackBlur.blur(blurWorking, radius);
        blurredBitmap = blurWorking.copy(Bitmap.Config.ARGB_8888, false);
    }

    /** 卡片默认配方（对齐 Catalog：lens(16dp, 32dp)，无染色、无模糊）。 */
    public Shader shaderFor(View view, float cornerRadius) {
        return shaderFor(view, cornerRadius, 16f, 32f, 0, false, false);
    }

    public Shader shaderFor(View view, float cornerRadius,
            float lensHeightDp, float lensAmountDp, int surfaceTint) {
        return shaderFor(view, cornerRadius, lensHeightDp, lensAmountDp, surfaceTint, false, true);
    }

    public Shader shaderFor(View view, float cornerRadius,
            float lensHeightDp, float lensAmountDp, int surfaceTint, boolean forceLens) {
        return shaderFor(view, cornerRadius, lensHeightDp, lensAmountDp, surfaceTint, forceLens, true);
    }

    /**
     * 给某个 View 生成采样它所在区域的液态玻璃着色器。
     *
     * <p>API 33+ 且开启折射（或 forceLens）时用 {@link LiquidGlassShaders#LIQUID_GLASS}：
     * refractionAmount 取负（库的放大镜式内凹弯折）、色散开启；
     * 其余情况退化为 BitmapShader——仍是实时抓取的玻璃底。失败返回 null。</p>
     */
    public Shader shaderFor(View view, float cornerRadius,
            float lensHeightDp, float lensAmountDp, int surfaceTint,
            boolean forceLens, boolean blurred) {
        Bitmap source = (blurred && !blurredIsFast && blurredBitmap != null) ? blurredBitmap : bitmap;
        if (source == null || source.isRecycled() || capturedW <= 0
            || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return null;
        }
        try {
            View content = contentRootOf(view);
            content.getLocationInWindow(rootLoc);
            view.getLocationInWindow(viewLoc);
            float dx = viewLoc[0] - rootLoc[0];
            float dy = viewLoc[1] - rootLoc[1];

            // 页面 px → 小图 px 的精确比例（不能四舍五入成整数倍，否则采样越界）
            float sx = source.getWidth() / (float) capturedW;
            float sy = source.getHeight() / (float) capturedH;
            BitmapShader contentShader = new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.setScale(sx, sy);
            matrix.postTranslate(dx * sx, dy * sy);
            contentShader.setLocalMatrix(matrix);

            if (!available() || (!shaderEnabled && !forceLens)) {
                return contentShader; // 无 AGSL：实时玻璃底（无透镜）
            }

            Object lensShader = lensShaders.get(view);
            if (lensShader == null) {
                lensShader = Class.forName("android.graphics.RuntimeShader")
                    .getConstructor(String.class)
                    .newInstance(LiquidGlassShaders.LIQUID_GLASS);
                lensShaders.put(view, lensShader);
            }
            Class<?> cls = lensShader.getClass();
            cls.getMethod("setInputShader", String.class, Shader.class).invoke(lensShader, "content", contentShader);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(lensShader, "size", (float) view.getWidth(), (float) view.getHeight());
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(lensShader, "offset", 0f, 0f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE)
                .invoke(lensShader, "cornerRadii", cornerRadius, cornerRadius, cornerRadius, cornerRadius);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(lensShader, "refractionHeight", lensHeightDp * density);
            // 库里 lens() 的 refractionAmount 取负值（放大镜式内凹弯折）
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(lensShader, "refractionAmount", -lensAmountDp * density);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(lensShader, "depthEffect", 0f);
            // 色散开启（库参数：chromaticAberration = 1）
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(lensShader, "chromaticAberration", 1f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(lensShader, "edgeLight", 0f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(lensShader, "lightDir", 0.28f, -1.0f);
            cls.getMethod("setColorUniform", String.class, Integer.TYPE)
                .invoke(lensShader, "surfaceTint", surfaceTint);
            return (Shader) lensShader;
        } catch (Throwable t) {
            return null;
        }
    }

    /** Highlight.Default 的角度高光着色器（宽 0.5dp、45°、falloff 1），失败返回 null。 */
    private Shader highlightShaderFor(View view, float cornerRadius) {
        if (!available()) {
            return null;
        }
        try {
            Object highlightShader = highlightShaders.get(view);
            if (highlightShader == null) {
                highlightShader = Class.forName("android.graphics.RuntimeShader")
                    .getConstructor(String.class)
                    .newInstance(LiquidGlassShaders.HIGHLIGHT);
                highlightShaders.put(view, highlightShader);
            }
            Class<?> cls = highlightShader.getClass();
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(highlightShader, "size", (float) view.getWidth(), (float) view.getHeight());
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE)
                .invoke(highlightShader, "cornerRadii", cornerRadius, cornerRadius, cornerRadius, cornerRadius);
            cls.getMethod("setColorUniform", String.class, Integer.TYPE)
                .invoke(highlightShader, "color", 0xFFFFFFFF);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(highlightShader, "angle", 0.7853982f); // 45°
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(highlightShader, "falloff", 1f);
            return (Shader) highlightShader;
        } catch (Throwable t) {
            return null;
        }
    }

    /**
     * 库的 Highlight 层：Default = 白色 50% + Plus 叠加 + 0.5dp 宽描边；
     * 无 AGSL 时退化为 Plain（白色 38% 细边）。
     */
    public void drawHighlight(Canvas canvas, View view, RectF rect, float cornerRadius) {
        float d = view.getResources().getDisplayMetrics().density;
        highlightPaint.setStyle(Paint.Style.STROKE);
        highlightPaint.setStrokeWidth(0.5f * d);
        Shader hs = highlightShaderFor(view, cornerRadius);
        if (hs != null) {
            highlightPaint.setShader(hs);
            highlightPaint.setAlpha(128); // 白色 50%
            highlightPaint.setXfermode(new android.graphics.PorterDuffXfermode(
                android.graphics.PorterDuff.Mode.ADD)); // BlendMode.Plus
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, highlightPaint);
            highlightPaint.setXfermode(null);
            highlightPaint.setShader(null);
            highlightPaint.setAlpha(255);
        } else {
            highlightPaint.setColor(0x61FFFFFF); // 白色 38%
            canvas.drawRoundRect(rect, cornerRadius, cornerRadius, highlightPaint);
        }
    }
}
