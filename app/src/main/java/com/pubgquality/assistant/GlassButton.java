package com.pubgquality.assistant;

import android.animation.ObjectAnimator;
import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Canvas;
import android.graphics.LinearGradient;
import android.graphics.Paint;
import android.graphics.RectF;
import android.graphics.Shader;
import android.util.AttributeSet;
import android.util.TypedValue;
import android.view.MotionEvent;

import com.google.android.material.button.MaterialButton;

/**
 * 液态玻璃按钮：对齐 Kyant Catalog 的 LiquidButton——胶囊形、真模糊玻璃底、
 * lens(12dp, 24dp) 透镜（AGSL 可用时）、方向性边缘光，按下有果冻回弹。
 * 继承 MaterialButton 以便现有代码 / 布局属性不用改。
 */
public class GlassButton extends MaterialButton {

    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint edge = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glassPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private boolean night;
    private boolean material;
    private boolean classic;
    private final Paint materialPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private ObjectAnimator animator;
    private android.graphics.Bitmap cache;
    private int enabledTextColor;

    public GlassButton(Context context) {
        this(context, null);
    }

    public GlassButton(Context context, AttributeSet attrs) {
        super(context, attrs);
        material = !ThemeUtil.isGlassStyle(context);
        classic = ThemeUtil.isClassicStyle(context);
        night = ThemeUtil.isNight(getContext());
        setBackground(null);
        setBackgroundTintList(null);
        setStateListAnimator(null);
        setAllCaps(false);
        build();
        if (material) {
            materialPaint.setColor(StyleKit.surfaceVariant(context));
            enabledTextColor = StyleKit.onSurface(context);
            setTextColor(enabledTextColor);
        }
        // MaterialButton 默认文字色是 colorOnPrimary（白），在浅色玻璃上不可见；只在仍是默认色时才改
        if (!material) {
            int onPrimary = resolveAttr("colorOnPrimary", 0xFFFFFFFF);
            if (getCurrentTextColor() == onPrimary) {
                enabledTextColor = resolveAttr("colorOnSurface", 0xFF1B1B1F);
                setTextColor(enabledTextColor);
            }
        }
    }

    /** Material 风格按钮用固定强调色（避免深色主题下 primary 被动态色冲淡成灰白）。 */
    private int accentColor() {
        switch (ThemeUtil.accent(getContext())) {
            case "blue": return 0xFF5B9BFF;
            case "purple": return 0xFFB18CFF;
            case "green": return 0xFF4CD9A6;
            case "pink": return 0xFFFF8FC7;
            case "red": return 0xFFFF6B6B;
            default: return 0xFFFFB74D;
        }
    }

    private int materialCorner = 16;

    /** 非玻璃模式使用 Miuix 的容器、文字和圆角，不再走玻璃或动态材质绘制。 */
    public void applyMiuixStyle(int backgroundColor, int textColor, float cornerDp) {
        materialCorner = Math.round(cornerDp);
        materialPaint.setColor(backgroundColor);
        enabledTextColor = textColor;
        setTextColor(textColor);
        invalidate();
    }

    private int resolveAttr(String name, int fallback) {
        int id = getResources().getIdentifier(name, "attr", getContext().getPackageName());
        TypedValue value = new TypedValue();
        if (id != 0 && getContext().getTheme().resolveAttribute(id, value, true)
            && value.type >= TypedValue.TYPE_FIRST_COLOR_INT
            && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        return fallback;
    }

    private float dp(float v) {
        return v * getResources().getDisplayMetrics().density;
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

    private void build() {
        base.setColor(night ? 0x26FFFFFF : 0xF2FFFFFF);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(dp(1));
        rim.setColor(night ? 0x33FFFFFF : 0x33000000);
        inner.setStyle(Paint.Style.STROKE);
        inner.setStrokeWidth(dp(2));
        inner.setColor(night ? 0x1A000000 : 0x10000000);
        edge.setStyle(Paint.Style.STROKE);
        edge.setStrokeWidth(dp(1));
        edge.setColor(night ? 0x1FFFFFFF : 0x0F000000);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rect.set(0, 0, w, h);
        float r = Math.min(h, w) / 2f;
        sheen.setShader(new LinearGradient(0, 0, w, h,
            new int[]{night ? 0x33FFFFFF : 0x80FFFFFF, 0x00FFFFFF, 0x00FFFFFF},
            new float[]{0f, 0.4f, 1f}, Shader.TileMode.CLAMP));
        corner = r;
        renderCache(w, h);
    }

    private float corner;

    private void renderCache(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (cache != null) {
            cache.recycle();
        }
        cache = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(cache);
        float r = Math.min(h, w) / 2f;
        c.drawRoundRect(rect, r, r, base);
        c.drawRoundRect(rect, r, r, sheen);
        c.drawRoundRect(rect, r, r, rim);
        RectF inset = new RectF(rect);
        inset.inset(dp(1), dp(1));
        c.drawRoundRect(inset, r - dp(1), r - dp(1), inner);
        c.drawRoundRect(rect, r, r, edge);
    }

    @Override
    protected void drawableStateChanged() {
        super.drawableStateChanged();
        if (isEnabled()) {
            if (enabledTextColor != 0) {
                setTextColor(enabledTextColor);
            }
        } else {
            if (enabledTextColor == 0) {
                enabledTextColor = getCurrentTextColor();
            }
            int onSurface = resolveAttr("colorOnSurface", 0xFF1B1B1F);
            setTextColor((onSurface & 0x00FFFFFF) | 0xB3000000);
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // 抓帧时玻璃本体不绘制：背景帧里需要是玻璃下面的真实内容，
        // 否则浅色模式的白色降级底会把内容盖住，透出来一片白
        if (GlassBackdrop.capturing && !material) {
            super.onDraw(canvas);
            return;
        }
        if (material) {
            float r = dp(materialCorner);
            canvas.drawRoundRect(rect, r, r, materialPaint);
            super.onDraw(canvas);
            return;
        }
        // Catalog LiquidButton：vibrancy + blur + lens(12dp, 24dp) + Highlight.Default
        if (!night && !GlassBackdrop.capturing && !GlassBackdrop.isSettings(getContext())) {
            android.view.View root = GlassBackdrop.contentRootOf(this);
            GlassBackdrop backdrop = GlassBackdrop.of(root);
            android.graphics.Shader shader = null;
            if (backdrop.ensure(root, this)) {
                shader = backdrop.shaderFor(this, corner, 12f, 24f, 0, false, true);
            }
            if (shader != null) {
                canvas.drawRoundRect(rect, corner, corner, base);
                glassPaint.setShader(shader);
                canvas.drawRoundRect(rect, corner, corner, glassPaint);
                // 库的 Highlight.Default：白色 50% Plus 叠加细边
                backdrop.drawHighlight(canvas, this, rect, corner);
                canvas.drawRoundRect(rect, corner, corner, rim);
                super.onDraw(canvas);
                return;
            }
        }
        if (cache != null && !cache.isRecycled()) {
            canvas.drawBitmap(cache, 0, 0, null);
        } else {
            renderCache(getWidth(), getHeight());
        }
        super.onDraw(canvas);
    }
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                animateScale(0.94f);
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                animateScale(1f);
                break;
            default:
                break;
        }
        return super.onTouchEvent(event);
    }

    private void animateScale(float target) {
        if (animator != null) {
            animator.cancel();
        }
        animator = ObjectAnimator.ofPropertyValuesHolder(this,
            android.animation.PropertyValuesHolder.ofFloat("scaleX", target),
            android.animation.PropertyValuesHolder.ofFloat("scaleY", target));
        animator.setDuration(target < 1f ? 90 : 260);
        if (target >= 1f) {
            animator.setInterpolator(new android.view.animation.OvershootInterpolator(1.6f));
        }
        animator.start();
    }
}
