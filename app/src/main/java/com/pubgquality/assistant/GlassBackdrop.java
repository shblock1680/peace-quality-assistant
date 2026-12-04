package com.pubgquality.assistant;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.Matrix;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import java.util.WeakHashMap;

/**
 * 共享背景帧：每帧（节流）把页面内容抓成一张小图，供所有玻璃组件以各自偏移采样，
 * 做到"每张卡片/按钮都折射真实背景"，而整页只抓一次。
 */
public final class GlassBackdrop {

    private static final int SCALE = 6; // 1/6 缩采样 ≈ 高斯模糊，越缩越糊
    private static final long MIN_INTERVAL_NS = 80_000_000L; // 80ms

    private static final WeakHashMap<View, GlassBackdrop> CACHE = new WeakHashMap<>();

    /** 正在抓帧：此时组件应退回普通绘制，避免递归。 */
    static boolean capturing;
    private static boolean shaderEnabled;

    private Bitmap bitmap;
    private long capturedAt;
    private final int[] rootLoc = new int[2];
    private final int[] viewLoc = new int[2];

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

    /** 抓一帧（节流），返回是否可用。抓帧本身不依赖 AGSL，模糊玻璃底全版本可用。 */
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
            canvas.drawColor(0xFF000000);
            canvas.scale(1f / SCALE, 1f / SCALE);
            // 只抓页面背景（壁纸/底色），不抓卡片自身内容，避免文字被折射出重影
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
            capturedAt = System.nanoTime();
            return true;
        } catch (Throwable t) {
            return false;
        } finally {
            capturing = false;
        }
    }

    /** 卡片默认配方（对齐 Catalog：lens(16dp, 32dp)，无表面染色）。 */
    public Shader shaderFor(View view, float cornerRadius) {
        return shaderFor(view, cornerRadius, 16f, 32f, 0);
    }

    /**
     * 给某个 View 生成采样它所在区域的液态玻璃着色器。
     *
     * <p>API 33+ 且开启「全组件折射」时用 {@link LiquidGlassShaders#LIQUID_GLASS}
     * 透镜着色器（lens 参数单位 dp，配方对齐 Kyant Catalog）；其余情况退化为
     * 缩采样 BitmapShader——仍然是真的模糊玻璃底，只是没有透镜弯折。失败返回 null。</p>
     */
    public Shader shaderFor(View view, float cornerRadius,
            float lensHeightDp, float lensAmountDp, int surfaceTint) {
        return shaderFor(view, cornerRadius, lensHeightDp, lensAmountDp, surfaceTint, false);
    }

    /**
     * @param forceLens 无视「全组件折射」开关强制使用 AGSL 透镜（底栏走自己的 glassFx 开关）
     */
    public Shader shaderFor(View view, float cornerRadius,
            float lensHeightDp, float lensAmountDp, int surfaceTint, boolean forceLens) {
        if (bitmap == null || bitmap.isRecycled() || view.getWidth() <= 0 || view.getHeight() <= 0) {
            return null;
        }
        try {
            View content = contentRootOf(view);
            content.getLocationInWindow(rootLoc);
            view.getLocationInWindow(viewLoc);
            float dx = viewLoc[0] - rootLoc[0];
            float dy = viewLoc[1] - rootLoc[1];

            BitmapShader contentShader = new BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.setScale((float) SCALE, (float) SCALE);
            matrix.postTranslate(-dx, -dy);
            contentShader.setLocalMatrix(matrix);

            if (!available() || (!shaderEnabled && !forceLens)) {
                return contentShader; // 无 AGSL：真模糊玻璃底
            }
            float density = view.getResources().getDisplayMetrics().density;
            boolean night = (view.getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;

            Object shader = Class.forName("android.graphics.RuntimeShader")
                .getConstructor(String.class)
                .newInstance(LiquidGlassShaders.LIQUID_GLASS);
            Class<?> cls = shader.getClass();
            cls.getMethod("setInputShader", String.class, Shader.class).invoke(shader, "content", contentShader);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(shader, "size", (float) view.getWidth(), (float) view.getHeight());
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(shader, "offset", 0f, 0f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE)
                .invoke(shader, "cornerRadii", cornerRadius, cornerRadius, cornerRadius, cornerRadius);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(shader, "refractionHeight", lensHeightDp * density);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(shader, "refractionAmount", lensAmountDp * density);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(shader, "depthEffect", 0.25f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(shader, "chromaticAberration", 1.4f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(shader, "edgeLight", night ? 0.7f : 0.9f);
            cls.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(shader, "lightDir", 0.28f, -1.0f);
            cls.getMethod("setColorUniform", String.class, Integer.TYPE)
                .invoke(shader, "surfaceTint", surfaceTint);
            return (Shader) shader;
        } catch (Throwable t) {
            return null;
        }
    }
}
