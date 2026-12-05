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
import android.widget.FrameLayout;

/**
 * 液态玻璃卡片：半透明底 + 左上柔光 + 45° 高光条 + 内阴影 + 细描边，
 * 风格对齐 Kyant0/AndroidLiquidGlass 的 Catalog 组件（玻璃层为自绘）。
 */
public class GlassCard extends FrameLayout {

    private final Paint base = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint sheen = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint rim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint inner = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint glow = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dispCyan = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint dispMagenta = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shaderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private boolean refraction;
    private final RectF rect = new RectF();
    private final Path path = new Path();
    private boolean night;
    private boolean material;
    private final Paint materialPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint materialStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
    private float corner;
    private android.graphics.Bitmap cache;
    /** true 时由 LiquidViews 的原版 Compose Backdrop 绘制，禁用旧抓帧管线。 */
    public boolean composeGlass;

    /** 切换到 Compose 玻璃层后，旧 View 着色器不再参与绘制。 */
    public void setComposeGlass(boolean enabled) {
        composeGlass = enabled;
        if (enabled) {
            GlassBackdrop.unregister(this);
        }
        invalidate();
    }

    public GlassCard(Context context) {
        this(context, null);
    }

    public GlassCard(Context context, AttributeSet attrs) {
        super(context, attrs);
        setWillNotDraw(false);
        night = ThemeUtil.isNight(getContext());
        corner = dp(20);
        refraction = ThemeUtil.refractionAll(context) && !GlassBackdrop.isSettings(context);
        GlassBackdrop.setShaderEnabled(refraction);
        dispCyan.setStyle(Paint.Style.STROKE);
        dispCyan.setStrokeWidth(dp(1.5f));
        dispCyan.setColor(0x3300C8FF);
        dispMagenta.setStyle(Paint.Style.STROKE);
        dispMagenta.setStrokeWidth(dp(1.5f));
        dispMagenta.setColor(0x33FF4FD8);
        material = !ThemeUtil.isGlassStyle(context);
        if (material) {
            corner = ThemeUtil.isClassicStyle(context) ? dp(20) : dp(16);
            int surface = resolve("colorSurface", 0xFFF7F7FA);
            // 安卓风格 90% 不透明；经典风格保持完全不透明
            int cardAlpha = ThemeUtil.isClassicStyle(context) ? 255 : Math.round(255f * 0.9f);
            materialPaint.setColor((surface & 0x00FFFFFF) | (cardAlpha << 24));
            materialStroke.setStyle(Paint.Style.STROKE);
            materialStroke.setStrokeWidth(dp(1));
            materialStroke.setColor(resolve("colorOutlineVariant", 0xFFD5D8DE));
        }
        buildPaints();
    }

    public void applyMaterialStyle(float cornerDp, int backgroundColor, int strokeColor,
                                   float strokeWidthDp) {
        corner = dp(cornerDp);
        materialPaint.setColor(backgroundColor);
        materialStroke.setStyle(Paint.Style.STROKE);
        materialStroke.setStrokeWidth(dp(strokeWidthDp));
        materialStroke.setColor(strokeColor);
        setClipToOutline(false);
        path.reset();
        path.addRoundRect(rect, corner, corner, Path.Direction.CW);
        invalidate();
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

    private void buildPaints() {
        base.setColor(night ? 0x1FFFFFFF : 0xF2F3F5F9);
        sheen.setShader(new LinearGradient(0, 0, 1, 1,
            new int[]{night ? 0x40FFFFFF : 0x66FFFFFF, 0x00FFFFFF, 0x00FFFFFF},
            new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        sheen.setAlpha(120);
        rim.setStyle(Paint.Style.STROKE);
        rim.setStrokeWidth(dp(1));
        rim.setColor(night ? 0x33FFFFFF : 0x33FFFFFF);
        inner.setStyle(Paint.Style.STROKE);
        inner.setColor(night ? 0x22000000 : 0x14000000);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(dp(1));
        border.setColor(night ? 0x22FFFFFF : 0x22000000);
        glow.setColor(night ? 0x14000000 : 0x0D000000);
    }

    @Override
    protected void onSizeChanged(int w, int h, int oldw, int oldh) {
        super.onSizeChanged(w, h, oldw, oldh);
        rect.set(0, 0, w, h);
        path.reset();
        path.addRoundRect(rect, corner, corner, Path.Direction.CW);
        sheen.setShader(new LinearGradient(0, 0, w, h,
            new int[]{night ? 0x40FFFFFF : 0x66FFFFFF, 0x00FFFFFF, 0x00FFFFFF},
            new float[]{0f, 0.35f, 1f}, Shader.TileMode.CLAMP));
        glow.setShader(new RadialGradient(w * 0.3f, 0f, Math.max(w, h) * 0.9f,
            new int[]{night ? 0x1AFFFFFF : 0x33FFFFFF, 0x00FFFFFF}, null, Shader.TileMode.CLAMP));
        renderCache(w, h);
    }

    /** 把玻璃层预渲染到位图，滚动时只贴图，避免每帧重画多层。 */
    private void renderCache(int w, int h) {
        if (w <= 0 || h <= 0) {
            return;
        }
        if (cache != null) {
            cache.recycle();
        }
        cache = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888);
        Canvas c = new Canvas(cache);
        c.drawRoundRect(rect, corner, corner, glow);
        c.drawRoundRect(rect, corner, corner, base);
        c.drawRoundRect(rect, corner, corner, sheen);
        RectF inset = new RectF(rect);
        inset.inset(dp(1), dp(1));
        c.drawRoundRect(inset, corner - dp(1), corner - dp(1), inner);
        inset.inset(dp(3), dp(3));
        inner.setStrokeWidth(dp(6));
        inner.setColor(night ? 0x1A000000 : 0x0F000000);
        c.drawRoundRect(inset, corner - dp(4), corner - dp(4), inner);
        c.drawRoundRect(rect, corner, corner, rim);
        c.drawRoundRect(rect, corner, corner, border);
    }

    private int resolve(String name, int fallback) {
        int id = getResources().getIdentifier(name, "attr", getContext().getPackageName());
        android.util.TypedValue tv = new android.util.TypedValue();
        if (id != 0 && getContext().getTheme().resolveAttribute(id, tv, true)
            && tv.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
            && tv.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) {
            return tv.data;
        }
        return fallback;
    }

    @Override
    protected void onDraw(Canvas canvas) {
        // Compose 卡片使用统一的原版 Backdrop；旧 View 抓帧和着色器必须完全退出，
        // 否则两套管线会互相采样玻璃层，产生彩色竖杠并造成整页反复重绘。
        if (composeGlass && !material) {
            super.onDraw(canvas);
            return;
        }
        // 抓帧时玻璃本体不绘制：背景帧里需要是玻璃下面的真实内容，
        // 否则浅色模式的白色降级底会把内容盖住，底栏透出来一片白
        if (GlassBackdrop.capturing && !material) {
            super.onDraw(canvas);
            return;
        }
        if (material) {
            canvas.drawRoundRect(rect, corner, corner, materialPaint);
            canvas.drawRoundRect(rect, corner, corner, materialStroke);
            super.onDraw(canvas);
            return;
        }
        // Catalog 卡片配方：vibrancy + lens(16dp, 32dp)，无染色、无模糊，Highlight.Default 收边
        if (!night && !GlassBackdrop.capturing && !GlassBackdrop.isSettings(getContext())) {
            android.view.View root = GlassBackdrop.contentRootOf(this);
            GlassBackdrop backdrop = GlassBackdrop.of(root);
            shaderPaint.setShader(null);
            if (backdrop.ensure(root, this)) {
                shaderPaint.setShader(backdrop.shaderFor(this, corner, 16f, 32f, 0, false, false));
            }
            if (shaderPaint.getShader() != null) {
                // 先铺玻璃底色：背景采样失败时也不会变成隐形卡片
                canvas.drawRoundRect(rect, corner, corner, base);
                canvas.drawRoundRect(rect, corner, corner, shaderPaint);
                backdrop.drawHighlight(canvas, this, rect, corner);
                canvas.drawRoundRect(rect, corner, corner, border);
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
}