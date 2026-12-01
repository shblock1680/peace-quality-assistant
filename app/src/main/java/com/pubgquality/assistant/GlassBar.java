package com.pubgquality.assistant;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapShader;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.os.Build;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 液态玻璃底栏。
 *
 * <p>折射算法参考 shuding/liquid-glass（MIT）与 xiaofangstudio/liquid-glass-web 的
 * SDF 位移思路：对玻璃内每个像素计算内缩圆角矩形 SDF，边缘处按法线方向采样背景并做
 * RGB 色散，中心保持平坦；Android 13+ 用 RuntimeShader(AGSL) 实现，低版本退化为
 * 多层渐变 + 高光描边的普通毛玻璃。</p>
 */
public class GlassBar extends LinearLayout {

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specularPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dispersionPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint backdropPaint = new Paint(Paint.FILTER_BITMAP_FLAG | Paint.ANTI_ALIAS_FLAG);
    private final Paint tintPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private static final int BACKDROP_ALPHA = 0xFF;
    private final Paint highlightShaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private Object highlightShader;
    private final RectF rect = new RectF();
    private final Path clipPath = new Path();

    private int selectedIndex;
    private float pillCenterX = -1f;
    private int fromIndex = -1;
    private android.animation.ValueAnimator pillAnimator;
    private int primaryColor;
    private boolean night;
    private OnSwipeListener swipeListener;
    private float downX;
    private float downY;
    private boolean intercepting;
    private final int touchSlop = android.view.ViewConfiguration.get(getContext()).getScaledTouchSlop();

    private View backdropSource;
    private Bitmap backdrop;
    private Object runtimeShader;
    private BitmapShader bitmapShader;
    private final int[] location = new int[2];
    private final Runnable captureTask = this::captureBackdrop;
    private long lastCaptureAt;
    private android.graphics.Bitmap glassCache;
    private boolean glassDirty = true;

    public GlassBar(Context context) {
        this(context, null);
    }

    public GlassBar(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        setOrientation(HORIZONTAL);
        setClipToPadding(false);
        setClipChildren(false);
        night = (getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
        primaryColor = resolveColor(androidx.appcompat.R.attr.colorPrimary, 0xFF5B9BFF);
        setPadding(dp(8), dp(6), dp(8), dp(6));
        android.graphics.ColorMatrix cm = new android.graphics.ColorMatrix();
        cm.setSaturation(1.75f);
        android.graphics.ColorMatrix bright = new android.graphics.ColorMatrix(new float[]{
            1.10f, 0, 0, 0, 10,
            0, 1.10f, 0, 0, 10,
            0, 0, 1.10f, 0, 10,
            0, 0, 0, 1, 0});
        cm.postConcat(bright);
        backdropPaint.setColorFilter(new android.graphics.ColorMatrixColorFilter(cm));
    }

    private int resolveColor(int attr, int fallback) {
        TypedValue value = new TypedValue();
        if (getContext().getTheme().resolveAttribute(attr, value, true)) {
            if (value.type >= TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
                return value.data;
            }
        }
        return fallback;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** 设置底栏背后内容的来源（用于抓取折射背景）。 */
    public void setBackdropSource(View source) {
        backdropSource = source;
        if (source != null) {
            source.getViewTreeObserver().addOnScrollChangedListener(
                () -> scheduleCapture());
            source.post(this::scheduleCapture);
            source.postDelayed(this::scheduleCapture, 400);
            source.postDelayed(this::scheduleCapture, 1200);
            source.postDelayed(this::scheduleCapture, 700);
        }
    }

    private void scheduleCapture() {
        if (!ThemeUtil.glassFx(getContext())) {
            return;
        }
        removeCallbacks(captureTask);
        postDelayed(captureTask, 200);
    }

    private void captureBackdrop() {
        long now = System.currentTimeMillis();
        if (now - lastCaptureAt < 300) {
            return;
        }
        lastCaptureAt = now;
        View source = backdropSource;
        if (source == null || getWidth() <= 0 || getHeight() <= 0) {
            return;
        }
        final int scale = 8;
        final int bw = Math.max(8, getWidth() / scale);
        final int bh = Math.max(8, getHeight() / scale);
        try {
            if (backdrop == null || backdrop.getWidth() != bw || backdrop.getHeight() != bh) {
                backdrop = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888);
            }
            Canvas canvas = new Canvas(backdrop);
            canvas.drawColor(0xFF000000);
            canvas.scale(1f / scale, 1f / scale);
            getLocationInWindow(location);
            canvas.translate(-location[0], -location[1]);
            source.draw(canvas);
            buildGlassShader();
            glassDirty = true;
            invalidate();
        } catch (Throwable ignored) {
        }
    }

    private void buildGlassShader() {
        if (!ThemeUtil.glassFx(getContext())) {
            glassPaint.setShader(null);
            highlightShaderPaint.setShader(null);
            return;
        }
        if (backdrop == null || Build.VERSION.SDK_INT < 33 || getWidth() == 0) {
            return;
        }
        try {
            if (runtimeShader == null) {
                runtimeShader = Class.forName("android.graphics.RuntimeShader")
                    .getConstructor(String.class)
                    .newInstance(LiquidGlassShaders.REFRACTION_DISPERSION);
            }
            bitmapShader = new BitmapShader(backdrop, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP);
            Matrix matrix = new Matrix();
            matrix.setScale((float) getWidth() / backdrop.getWidth(),
                (float) getHeight() / backdrop.getHeight());
            bitmapShader.setLocalMatrix(matrix);

            Class<?> shaderClass = runtimeShader.getClass();
            shaderClass.getMethod("setInputShader", String.class, Shader.class)
                .invoke(runtimeShader, "content", bitmapShader);
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(runtimeShader, "size", (float) getWidth(), (float) getHeight());
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(runtimeShader, "offset", 0f, 0f);
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE)
                .invoke(runtimeShader, "cornerRadii", dp(20), dp(20), dp(20), dp(20));
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(runtimeShader, "refractionHeight", dp(30));
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(runtimeShader, "refractionAmount", dp(14));
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(runtimeShader, "depthEffect", 0.25f);
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(runtimeShader, "chromaticAberration", 1.6f);
            glassPaint.setShader((Shader) runtimeShader);
            android.util.Log.i("DSH", "AGSL refraction on " + getWidth() + "x" + getHeight());
            buildHighlightShader();
        } catch (Throwable t) {
            android.util.Log.e("DSH", "AGSL fail: " + t);
            runtimeShader = null;
            glassPaint.setShader(null);
        }
    }

    public interface OnSwipeListener {
        /** -1 = 向左滑（下一个），1 = 向右滑（上一个）。 */
        void onSwipe(int direction);
    }

    public void setOnSwipeListener(OnSwipeListener listener) {
        swipeListener = listener;
    }

    @Override
    public boolean onInterceptTouchEvent(android.view.MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_DOWN:
                downX = ev.getX();
                downY = ev.getY();
                intercepting = false;
                break;
            case android.view.MotionEvent.ACTION_MOVE:
                float dx = ev.getX() - downX;
                float dy = ev.getY() - downY;
                if (Math.abs(dx) > touchSlop * 1.5f && Math.abs(dx) > Math.abs(dy) * 1.3f) {
                    intercepting = true;
                    return true;
                }
                break;
            default:
                break;
        }
        return false;
    }

    @Override
    public boolean onTouchEvent(android.view.MotionEvent ev) {
        switch (ev.getActionMasked()) {
            case android.view.MotionEvent.ACTION_UP:
            case android.view.MotionEvent.ACTION_CANCEL:
                if (intercepting) {
                    float dx = ev.getX() - downX;
                    intercepting = false;
                    if (swipeListener != null && Math.abs(dx) > dp(40)) {
                        swipeListener.onSwipe(dx < 0 ? -1 : 1);
                    }
                }
                return true;
            default:
                return true;
        }
    }

    public void setFromIndex(int from) {
        fromIndex = from;
    }

    public void setSelectedIndex(int index) {
        selectedIndex = index;
        for (int i = 0; i < getChildCount(); i++) {
            View item = getChildAt(i);
            boolean active = i == index;
            item.setAlpha(active ? 1f : 0.62f);
            ImageView icon = item.findViewById(R.id.tabIcon);
            TextView label = item.findViewById(R.id.tabLabel);
            if (icon != null) {
                icon.setColorFilter(active ? primaryColor : 0xFF9AA3AF);
            }
            if (label != null) {
                label.setTextColor(active ? primaryColor : (night ? 0xFFB8C0CC : 0xFF5F6673));
                label.setTypeface(null, active
                    ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            }
        }
        if (fromIndex >= 0 && fromIndex != index) {
            final int from = fromIndex;
            postDelayed(() -> animatePill(from, index), 90);
            fromIndex = -1;
        } else {
            pillCenterX = -1f;
            invalidate();
        }
    }

    /** 在当前页面把胶囊滑到目标 tab，动画进行到一半时执行 after（用于切页）。 */
    public void animateTo(int index, Runnable after) {
        if (index < 0 || index >= getChildCount() || index == selectedIndex) {
            if (after != null) {
                after.run();
            }
            return;
        }
        int from = selectedIndex;
        applySelection(index);
        animatePill(from, index);
        postDelayed(after, 150);
    }

    /** 只更新样式，不动胶囊位置。 */
    private void applySelection(int index) {
        selectedIndex = index;
        for (int i = 0; i < getChildCount(); i++) {
            View item = getChildAt(i);
            boolean active = i == index;
            item.setAlpha(active ? 1f : 0.62f);
            ImageView icon = item.findViewById(R.id.tabIcon);
            TextView label = item.findViewById(R.id.tabLabel);
            if (icon != null) {
                icon.setColorFilter(active ? primaryColor : 0xFF9AA3AF);
            }
            if (label != null) {
                label.setTextColor(active ? primaryColor : (night ? 0xFFB8C0CC : 0xFF5F6673));
                label.setTypeface(null, active
                    ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            }
        }
    }
    /** 点击时的果冻缩放。 */
    public void jelly(int index) {
        View item = getChildAt(index);
        if (item == null) {
            return;
        }
        item.animate().cancel();
        item.animate().withLayer().scaleX(0.92f).scaleY(0.92f).setDuration(70)
            .withEndAction(() -> item.animate()
                .scaleX(1.06f).scaleY(1.06f).setDuration(120)
                .withEndAction(() -> item.animate()
                    .scaleX(1f).scaleY(1f).setDuration(180)
                    .setInterpolator(new android.view.animation.OvershootInterpolator(1.8f))
                    .start())
                .start())
            .start();
    }

    private void animatePill(int from, int to) {
        if (getChildAt(from) == null || getChildAt(to) == null) {
            return;
        }
        if (getChildAt(from).getWidth() == 0 || getWidth() == 0) {
            // 布局还没完成，等一帧再开始，保证胶囊从旧位置滑出
            postDelayed(() -> animatePill(from, to), 40);
            return;
        }
        final float start = pillCenterOf(from);
        final float end = pillCenterOf(to);
        if (pillAnimator != null) {
            pillAnimator.cancel();
        }
        pillCenterX = start;
        pillAnimator = android.animation.ValueAnimator.ofFloat(start, end);
        pillAnimator.setDuration(300);
        pillAnimator.setInterpolator(new android.view.animation.OvershootInterpolator(1.2f));
        pillAnimator.addUpdateListener(a -> {
            pillCenterX = (float) a.getAnimatedValue();
            invalidate();
        });
        pillAnimator.start();
    }

    private float pillCenterOf(int index) {
        View item = getChildAt(index);
        if (item == null) {
            return 0f;
        }
        return item.getLeft() + item.getWidth() / 2f;
    }

    public int getSelectedIndex() {
        return selectedIndex;
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float inset = dp(1.2f);
        rect.set(inset, inset, w - inset, h - inset);
        buildShaders();
        glassDirty = true;
        scheduleCapture();
    }

    private void buildShaders() {
        float radius = dp(20);
        // 与 GlassCard 完全一致
        bodyPaint.setShader(null);
        bodyPaint.setColor(night ? 0x14FFFFFF : 0x59FFFFFF);

        sheenPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            new int[]{night ? 0x22FFFFFF : 0x33FFFFFF, 0x00FFFFFF, 0x00FFFFFF},
            new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));

        glowPaint.setShader(new RadialGradient(
            rect.left + rect.width() * 0.30f, rect.top,
            Math.max(rect.width(), rect.height()) * 0.9f,
            new int[]{night ? 0x12FFFFFF : 0x1AFFFFFF, 0x00FFFFFF},
            null, Shader.TileMode.CLAMP));

        innerShadowPaint.setStyle(Paint.Style.STROKE);
        innerShadowPaint.setColor(night ? 0x22000000 : 0x14000000);

        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dp(1));
        rimPaint.setColor(night ? 0x33FFFFFF : 0x80FFFFFF);

        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(1));
        edgePaint.setColor(night ? 0x22FFFFFF : 0x12FFFFFF);

        pillPaint.setShader(null);
        pillPaint.setColor(withAlpha(primaryColor, night ? 46 : 38));

        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
        glassDirty = true;
    }

    /** 按纯 CSS 液态玻璃的构成叠加：内阴影、45° 高光、双层描边、内圈细线。 */
    private void drawCssGlass(Canvas canvas, float radius, boolean withSpecular) {
        innerShadowPaint.setStyle(Paint.Style.STROKE);
        innerShadowPaint.setStrokeWidth(dp(3));
        innerShadowPaint.setColor(night ? 0x12000000 : 0x14000000);
        RectF inset = new RectF(rect.left + dp(2), rect.top + dp(2),
            rect.right - dp(2), rect.bottom - dp(2));
        canvas.drawRoundRect(inset, radius - dp(2), radius - dp(2), innerShadowPaint);
        innerShadowPaint.setStrokeWidth(dp(6));
        innerShadowPaint.setColor(night ? 0x0A000000 : 0x0D000000);
        inset.inset(dp(3), dp(3));
        canvas.drawRoundRect(inset, radius - dp(4), radius - dp(4), innerShadowPaint);

        if (withSpecular) {
        specularPaint.setShader(new LinearGradient(
            rect.left, rect.bottom, rect.right, rect.top,
            new int[]{0x33FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x33FFFFFF},
            new float[]{0f, 0.10f, 0.90f, 1f},
            Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, radius, radius, specularPaint);
        }

        circlePaint.setStyle(Paint.Style.STROKE);
        circlePaint.setStrokeWidth(dp(1));
        circlePaint.setColor(0x33FFFFFF);
        RectF inner = new RectF(rect.left + dp(4.5f), rect.top + dp(4.5f),
            rect.right - dp(4.5f), rect.bottom - dp(4.5f));
        canvas.drawRoundRect(inner, radius - dp(4.5f), radius - dp(4.5f), circlePaint);

        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(1));
        edgePaint.setColor(night ? 0x40FFFFFF : 0x1FFFFFFF);
        canvas.drawRoundRect(rect, radius, radius, edgePaint);
    }

    /** 用库里的角度高光着色器，替代单纯的 45° 渐变条。 */
    private void buildHighlightShader() {
        if (Build.VERSION.SDK_INT < 33) {
            return;
        }
        try {
            if (highlightShader == null) {
                highlightShader = Class.forName("android.graphics.RuntimeShader")
                    .getConstructor(String.class)
                    .newInstance(LiquidGlassShaders.HIGHLIGHT);
            }
            Class<?> shaderClass = highlightShader.getClass();
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE, Float.TYPE)
                .invoke(highlightShader, "size", (float) getWidth(), (float) getHeight());
            shaderClass.getMethod("setFloatUniform", String.class,
                    Float.TYPE, Float.TYPE, Float.TYPE, Float.TYPE)
                .invoke(highlightShader, "cornerRadii", dp(20), dp(20), dp(20), dp(20));
            shaderClass.getMethod("setColorUniform", String.class, Integer.TYPE)
                .invoke(highlightShader, "color", night ? 0x40FFFFFF : 0x80FFFFFF);
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(highlightShader, "angle", -0.85f);
            shaderClass.getMethod("setFloatUniform", String.class, Float.TYPE)
                .invoke(highlightShader, "falloff", 2.2f);
            highlightShaderPaint.setShader((Shader) highlightShader);
            android.util.Log.i("DSH", "AGSL highlight on");
        } catch (Throwable t) {
            highlightShader = null;
            highlightShaderPaint.setShader(null);
        }
    }
    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    /** 把玻璃层（折射/高光/描边）预渲染到位图，滑动时只贴图。 */
    /** 与 GlassCard 完全一致：柔光 + 半透明白底 + 45° 高光 + 内阴影 + 白色细边 + 外描边。 */
    private void renderGlassCache() {
        int w = getWidth();
        int h = getHeight();
        if (w <= 0 || h <= 0) {
            return;
        }
        if (glassCache == null || glassCache.getWidth() != w || glassCache.getHeight() != h) {
            if (glassCache != null) {
                glassCache.recycle();
            }
            glassCache = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        }
        Canvas canvas = new Canvas(glassCache);
        float radius = dp(20);
        canvas.drawRoundRect(rect, radius, radius, glowPaint);
        canvas.drawRoundRect(rect, radius, radius, bodyPaint);
        canvas.drawRoundRect(rect, radius, radius, sheenPaint);
        RectF inset = new RectF(rect);
        inset.inset(dp(1), dp(1));
        innerShadowPaint.setStrokeWidth(dp(2));
        innerShadowPaint.setColor(night ? 0x22000000 : 0x14000000);
        canvas.drawRoundRect(inset, radius - dp(1), radius - dp(1), innerShadowPaint);
        inset.inset(dp(3), dp(3));
        innerShadowPaint.setStrokeWidth(dp(6));
        innerShadowPaint.setColor(night ? 0x1A000000 : 0x0F000000);
        canvas.drawRoundRect(inset, radius - dp(4), radius - dp(4), innerShadowPaint);
        canvas.drawRoundRect(rect, radius, radius, rimPaint);
        canvas.drawRoundRect(rect, radius, radius, edgePaint);
        glassDirty = false;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = dp(20);
        // 外阴影
        shadowPaint.setColor(0x1F000000);
        canvas.drawRoundRect(rect.left, rect.top + dp(5), rect.right, rect.bottom + dp(5),
            radius, radius, shadowPaint);
        shadowPaint.setColor(0x26000000);
        canvas.drawRoundRect(rect.left, rect.top + dp(2), rect.right, rect.bottom + dp(2),
            radius, radius, shadowPaint);

        canvas.save();
        canvas.clipPath(clipPath);
        // 玻璃主体：优先 AGSL 折射，折射时不再叠白色高光，避免盖住背景
        if (glassPaint.getShader() != null) {
            canvas.drawRoundRect(rect, radius, radius, glassPaint);
            if (highlightShaderPaint.getShader() != null) {
                canvas.drawRoundRect(rect, radius, radius, highlightShaderPaint);
            }
            drawCssGlass(canvas, radius, false);
        } else {
            canvas.drawRoundRect(rect, radius, radius, glowPaint);
            canvas.drawRoundRect(rect, radius, radius, bodyPaint);
            canvas.drawRoundRect(rect, radius, radius, sheenPaint);
            drawCssGlass(canvas, radius, true);
        }
        canvas.restore();

        // 白边 + 外描边
        canvas.drawRoundRect(rect, radius, radius, rimPaint);
        canvas.drawRoundRect(rect, radius, radius, edgePaint);

        // 选中胶囊
        if (selectedIndex >= 0 && selectedIndex < getChildCount()) {
            View item = getChildAt(selectedIndex);
            if (item.getWidth() > 0) {
                float center = pillCenterX >= 0 ? pillCenterX : pillCenterOf(selectedIndex);
                float pillH = getHeight() - getPaddingTop() - getPaddingBottom() - dp(2);
                float halfH = pillH / 2f;
                float halfW = halfH * 1.15f;
                float cy = getPaddingTop() + getPaddingBottom() + pillH / 2f;
                RectF pill = new RectF(
                    center - halfW,
                    cy - halfH,
                    center + halfW,
                    cy + halfH);
                canvas.drawOval(pill, pillPaint);
            }
        }
        super.onDraw(canvas);
    }
}
