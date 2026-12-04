package com.pubgquality.assistant;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Path;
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
 * <p>渲染管线逐字对齐 Kyant0/AndroidLiquidGlass 的 Catalog「LiquidBottomTabs」：
 * 胶囊外形（Capsule）→ vibrancy（饱和度 1.5）→ blur(8dp) → lens(24dp, 24dp) →
 * 表面 40% 容器染色（浅色 #FAFAFA / 深色 #121212）→ Highlight.Default
 * （白色 50%、Plus 叠加、0.5dp 描边、45°）→ Shadow（黑 10%、偏移 +4dp）。
 * 选中 thumb 为 10% 黑/白胶囊。所有效果通过 {@link GlassBackdrop} 共享管线实现，
 * 无 AGSL 的设备退化为 vibrancy + blur 的真模糊玻璃底 + Plain 高光。</p>
 */
public class GlassBar extends LinearLayout {

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rimPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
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

    /** Catalog 的 Capsule 形状：圆角取高度一半。 */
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
    protected void onAttachedToWindow() {
        super.onAttachedToWindow();
        GlassBackdrop.register(this); // 滚动时逐帧重绘，玻璃底实时跟随
    }

    @Override
    protected void onDetachedFromWindow() {
        super.onDetachedFromWindow();
        GlassBackdrop.unregister(this);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        float inset = dp(1.2f);
        rect.set(inset, inset, w - inset, h - inset);
        buildPaints();
    }

    private void buildPaints() {
        // 40% 容器染色（Catalog containerColor）：浅色 #FAFAFA / 深色 #121212
        bodyPaint.setShader(null);
        bodyPaint.setColor(night ? 0x66121212 : 0x66FAFAFA);

        rimPaint.setStyle(Paint.Style.STROKE);
        rimPaint.setStrokeWidth(dp(0.5f));
        rimPaint.setColor(night ? 0x33FFFFFF : 0x40FFFFFF);

        // Catalog 选中 thumb：浅色主题 10% 黑 / 深色主题 10% 白
        pillPaint.setShader(null);
        pillPaint.setColor(night ? 0x1AFFFFFF : 0x1A000000);

        clipPath.reset();
        clipPath.addRoundRect(rect, cornerRadius(), cornerRadius(), Path.Direction.CW);
    }

    /** 共享玻璃底：vibrancy + blur(8dp)，开折射时为 lens(24dp, 24dp) 透镜。 */
    private Shader resolveGlassShader(GlassBackdrop backdrop, float radius) {
        int tint = night ? 0x66121212 : 0x66FAFAFA;
        return backdrop.shaderFor(this, radius, 24f, 24f, tint,
            ThemeUtil.glassFx(getContext()), true);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = cornerRadius();

        // Shadow.Default：黑 10%、y 偏移 +4dp、大半径柔化
        shadowPaint.setColor(0x1A000000);
        canvas.drawRoundRect(rect.left, rect.top + dp(4), rect.right, rect.bottom + dp(4),
            radius, radius, shadowPaint);
        shadowPaint.setColor(0x0D000000);
        canvas.drawRoundRect(rect.left, rect.top + dp(9), rect.right, rect.bottom + dp(9),
            radius, radius, shadowPaint);

        GlassBackdrop backdrop = null;
        Shader glass = null;
        if (!GlassBackdrop.capturing && !GlassBackdrop.isSettings(getContext())) {
            View root = GlassBackdrop.contentRootOf(this);
            if (root != null) {
                backdrop = GlassBackdrop.of(root);
                if (backdrop.ensure(root)) {
                    glass = resolveGlassShader(backdrop, radius);
                }
            }
        }

        canvas.save();
        canvas.clipPath(clipPath);
        if (glass != null) {
            glassPaint.setShader(glass);
            canvas.drawRoundRect(rect, radius, radius, glassPaint);
        } else {
            // 玻璃底尚未就绪：纯 40% 容器染色
            glassPaint.setShader(null);
            canvas.drawRoundRect(rect, radius, radius, bodyPaint);
        }
        canvas.restore();

        // Highlight.Default（白色 50% Plus 高光边）+ 细轮廓
        if (backdrop != null) {
            backdrop.drawHighlight(canvas, this, rect, radius);
        }
        canvas.drawRoundRect(rect, radius, radius, rimPaint);

        // 选中 thumb（10% 黑/白胶囊）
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
