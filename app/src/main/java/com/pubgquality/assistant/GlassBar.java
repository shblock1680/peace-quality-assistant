package com.pubgquality.assistant;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.RadialGradient;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.View;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * 苹果液态玻璃（Liquid Glass）底栏。
 *
 * <p>视觉与配方对齐 Kyant0/AndroidLiquidGlass 的 Catalog「LiquidBottomTabs」：
 * 胶囊外形；真实模糊玻璃底（{@link GlassBackdrop} 缩采样壁纸/背景，非 AGSL 设备也有）；
 * 开启折射后叠加 lens(24dp, 24dp) 透镜与色散；表面 40% 容器染色
 * （浅色 #FAFAFA / 深色 #121212）；方向性边缘光（顶部高光带 + 细亮线、底部背光）；
 * 选中 thumb 为 10% 黑/白胶囊；下方一枚大而软的漂浮投影。</p>
 *
 * <p>折射算法参考 shuding/liquid-glass（MIT）与 Kyant0/AndroidLiquidGlass（Apache 2.0）。</p>
 */
public class GlassBar extends LinearLayout {

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheenPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint specularPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint circlePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edgePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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

    /**
     * 旧接口保留（GlassNav 会调）：玻璃底现在统一走 {@link GlassBackdrop} 共享抓帧，
     * 底栏不再自己截图，这里只需触发一次重绘。
     */
    public void setBackdropSource(View source) {
        postInvalidate();
    }

    /** 苹果液态玻璃为胶囊形：圆角取玻璃高度的一半。 */
    private float cornerRadius() {
        float h = rect.height() > 0 ? rect.height() : dp(64);
        return h / 2f;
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
    }

    private void buildShaders() {
        float radius = cornerRadius();
        bodyPaint.setShader(null);
        bodyPaint.setColor(night ? 0x10FFFFFF : 0x33FFFFFF);

        // 顶部受光的竖向柔光（苹果液态玻璃的光从上往下衰减）
        sheenPaint.setShader(new LinearGradient(rect.left, rect.top, rect.left, rect.bottom,
            new int[]{night ? 0x26FFFFFF : 0x40FFFFFF,
                night ? 0x08FFFFFF : 0x12FFFFFF, 0x00FFFFFF},
            new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));

        glowPaint.setShader(new RadialGradient(
            rect.left + rect.width() * 0.30f, rect.top,
            Math.max(rect.width(), rect.height()) * 0.9f,
            new int[]{night ? 0x12FFFFFF : 0x1AFFFFFF, 0x00FFFFFF},
            null, Shader.TileMode.CLAMP));

        innerShadowPaint.setStyle(Paint.Style.STROKE);
        innerShadowPaint.setColor(night ? 0x22000000 : 0x14000000);

        // 轮廓亮边也带方向：顶部最亮，向底部渐隐
        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dp(1));
        rimPaint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
            new int[]{night ? 0x66FFFFFF : 0xCCFFFFFF,
                night ? 0x2EFFFFFF : 0x66FFFFFF,
                night ? 0x14FFFFFF : 0x2EFFFFFF},
            new float[]{0f, 0.45f, 1f}, Shader.TileMode.CLAMP));

        edgePaint.setStyle(Paint.Style.STROKE);
        edgePaint.setStrokeWidth(dp(1));
        edgePaint.setColor(night ? 0x22FFFFFF : 0x12FFFFFF);

        // Catalog 选中 thumb：浅色主题 10% 黑 / 深色主题 10% 白，比主题色胶囊更像 iOS
        pillPaint.setShader(null);
        pillPaint.setColor(night ? 0x1AFFFFFF : 0x1A000000);

        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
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
                new int[]{0x22FFFFFF, 0x00FFFFFF, 0x00FFFFFF, 0x22FFFFFF},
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

    /** 方向性边缘光：顶部受光细亮线 + 底部背光阴影，苹果液态玻璃的光源感。 */
    private void drawDirectionalLight(Canvas canvas, float radius) {
        // 顶部细亮线：只在最上沿几像素内可见
        highlightPaint.setStyle(Paint.Style.STROKE);
        highlightPaint.setStrokeWidth(dp(1.2f));
        highlightPaint.setShader(new LinearGradient(0, rect.top, 0, rect.top + dp(3.5f),
            night ? 0x99FFFFFF : 0xF2FFFFFF, 0x00FFFFFF, Shader.TileMode.CLAMP));
        canvas.drawRoundRect(rect, radius, radius, highlightPaint);
        highlightPaint.setShader(null);

        // 底部内侧背光阴影，增加玻璃厚度
        innerShadowPaint.setStyle(Paint.Style.STROKE);
        innerShadowPaint.setStrokeWidth(dp(2));
        innerShadowPaint.setShader(new LinearGradient(0, rect.bottom - dp(9), 0, rect.bottom - dp(1),
            0x00000000, night ? 0x59000000 : 0x2E000000, Shader.TileMode.CLAMP));
        RectF shade = new RectF(rect);
        shade.inset(dp(1.5f), dp(1.5f));
        canvas.drawRoundRect(shade, radius - dp(1.5f), radius - dp(1.5f), innerShadowPaint);
        innerShadowPaint.setShader(null);
    }

    /** 取共享玻璃底：壁纸/背景的缩采样模糊图；开启折射时为 AGSL 透镜着色器。 */
    private Shader resolveGlassShader(float radius) {
        if (GlassBackdrop.capturing || GlassBackdrop.isSettings(getContext())) {
            return null;
        }
        View root = GlassBackdrop.contentRootOf(this);
        if (root == null) {
            return null;
        }
        GlassBackdrop backdrop = GlassBackdrop.of(root);
        if (!backdrop.ensure(root)) {
            return null;
        }
        // Catalog LiquidBottomTabs 配方：lens(24dp, 24dp) + containerColor 40%
        int tint = night ? 0x66121212 : 0x66FAFAFA;
        return backdrop.shaderFor(this, radius, 24f, 24f, tint,
            ThemeUtil.glassFx(getContext()));
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = cornerRadius();
        // 漂浮投影：一层大而软 + 一层贴底
        shadowPaint.setColor(0x14000000);
        canvas.drawRoundRect(rect.left, rect.top + dp(7), rect.right, rect.bottom + dp(7),
            radius, radius, shadowPaint);
        shadowPaint.setColor(0x2E000000);
        canvas.drawRoundRect(rect.left, rect.top + dp(2.5f), rect.right, rect.bottom + dp(2.5f),
            radius, radius, shadowPaint);

        canvas.save();
        canvas.clipPath(clipPath);
        Shader glass = resolveGlassShader(radius);
        if (glass != null) {
            // 共享玻璃底（模糊壁纸/背景，开折射时为透镜）
            glassPaint.setShader(glass);
            canvas.drawRoundRect(rect, radius, radius, glassPaint);
            canvas.drawRoundRect(rect, radius, radius, sheenPaint);
        } else {
            // 玻璃底尚未就绪：多层渐变白玻璃
            glassPaint.setShader(null);
            canvas.drawRoundRect(rect, radius, radius, glowPaint);
            canvas.drawRoundRect(rect, radius, radius, bodyPaint);
            canvas.drawRoundRect(rect, radius, radius, sheenPaint);
            drawCssGlass(canvas, radius, true);
        }
        canvas.restore();

        // 方向性边缘光（顶部亮线 / 底部背光）+ 轮廓描边
        drawDirectionalLight(canvas, radius);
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
