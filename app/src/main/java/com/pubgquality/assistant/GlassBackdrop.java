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
 * 共享背景帧：每帧（节流）把页面真实内容抓成一张小图，逐字对齐
 * Kyant0/AndroidLiquidGlass 的 backdrop 管线——vibrancy（饱和度 1.5 的官方矩阵）、
 * blur（Stack Blur，对应库的 blur 效果）、lens（SDF 折射着色器，参数语义与库一致：
 * refractionAmount 取负、depthEffect/chromaticAberration 默认关）。
 * 整页只抓一次，所有玻璃组件按各自位置采样同一张底。
 */
public final class GlassBackdrop {

    private static final int SCALE = 6; // 1/6 缩采样，配合 Stack Blur ≈ 库的 blur 效果
    private static final long MIN_INTERVAL_NS = 80_000_000L; // 80ms

    private static final WeakHashMap<View, GlassBackdrop> CACHE = new WeakHashMap<>();

    /** 正在抓帧：此时组件应退回普通绘制，避免递归。 */
    static boolean capturing;
    private static boolean shaderEnabled;

    private Bitmap bitmap;          // 原图 + vibrancy（卡片用，库里卡片不带 blur）
    private Bitmap blurredBitmap;   // 原图 + vibrancy + blur（底栏/按钮用）
    private long capturedAt;
    private final int[] rootLoc = new int[2];
    private final int[] viewLoc = new int[2];
    private Object lensShader;
    private Object highlightShader;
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

    /** 抓一帧（节流）：先铺底色/壁纸，再抓页面真实内容，最后 vibrancy + blur。 */
    public boolean ensure(View contentRoot) {
        if (contentRoot == null) {
            return false;
        }
        long now = System.nanoTime();
        if (bitmap != null && now - capturedAt < MIN_INTERVAL_NS) {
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
        try {
            int bw = Math.max(8, w / SCALE);
            int bh = Math.max(8, h / SCALE);
            if (bitmap == null || bitmap.getWidth() != bw || bitmap.getHeight() != bh) {
                if (bitmap != null) {
                    bitmap.recycle();
                }
                bitmap = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            }
            capturing = true;
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(1f / SCALE, 1f / SCALE);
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
            // 再抓页面真实内容（对应库的 layerBackdrop 全帧捕获）
            contentRoot.draw(canvas);
            applyVibrancy(bitmap);
            rebuildBlurred(ctx);
            capturedAt = System.nanoTime();
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            capturing = false;
        }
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

    /** 库的 blur(8dp)：换算到 1/6 小图上的 Stack Blur 半径。 */
    private void rebuildBlurred(Context ctx) {
        if (bitmap == null) {
            return;
        }
        if (blurredBitmap != null) {
            blurredBitmap.recycle();
        }
        blurredBitmap = bitmap.copy(Bitmap.Config.ARGB_8888, true);
        float density = ctx.getResources().getDisplayMetrics().density;
        int radius = Math.max(1, Math.round(8f * density / SCALE));
        StackBlur.blur(blurredBitmap, radius);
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
     * <p>API 33+ 且开启折射（或 forceLens）时用 {@link LiquidGlassShaders#LIQUID_GLASS}，
     * 参数语义与库一致：refractionAmount 取负（放大镜式弯折）、depthEffect/
     * chromaticAberration 默认 0（Catalog 组件均未开启）；其余情况退化为
     * BitmapShader——仍然是 vibrancy + blur 处理过的真模糊玻璃底。失败返回 null。</p>
     */
    public Shader shaderFor(View view, float cornerRadius,
            float lensHeightDp, float lensAmountDp, int surfaceTint,
            boolean forceLens, boolean blurred) {
        Bitmap source = blurred ? blurredBitmap : bitmap;
        if (source == null || source.isRecycled() || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return null;
        }
        try {
            View content = contentRootOf(view);
            content.getLocationInWindow(rootLoc);
            view.getLocationInWindow(viewLoc);
            float dx = viewLoc[0] - rootLoc[0];
            float dy = viewLoc[1] - rootLoc[1];

            BitmapShader contentShader = new BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.setScale((float) SCALE, (float) SCALE);
            matrix.postTranslate(-dx, -dy);
            contentShader.setLocalMatrix(matrix);

            if (!available() || (!shaderEnabled && !forceLens)) {
                return contentShader; // 无 AGSL：真模糊玻璃底
            }
            float density = view.getResources().getDisplayMetrics().density;

            if (lensShader == null) {
                lensShader = Class.forName("android.graphics.RuntimeShader")
                    .getConstructor(String.class)
                    .newInstance(LiquidGlassShaders.LIQUID_GLASS);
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
            // Catalog 组件均未开 depthEffect / chromaticAberration / 额外边缘光
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(lensShader, "depthEffect", 0f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(lensShader, "chromaticAberration", 0f);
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
            if (highlightShader == null) {
                highlightShader = Class.forName("android.graphics.RuntimeShader")
                    .getConstructor(String.class)
                    .newInstance(LiquidGlassShaders.HIGHLIGHT);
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
        float density = view.getResources().getDisplayMetrics().density;
        highlightPaint.setStyle(Paint.Style.STROKE);
        highlightPaint.setStrokeWidth(0.5f * density);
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
