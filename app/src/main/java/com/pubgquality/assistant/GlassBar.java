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
 * 液态玻璃底栏：半透明玻璃质感 + 渐变高光 + 描边 + 选中胶囊。
 * 纯自绘，不依赖第三方库；颜色跟随主题（Material You 动态取色）。
 */
public class GlassBar extends LinearLayout {

    private final Paint bodyPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint borderPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint highlightPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint shadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint pillPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF rect = new RectF();
    private final Path clipPath = new Path();

    private int selectedIndex;
    private int primaryColor;
    private boolean night;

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
        int id = getContext().getResources().getIdentifier("colorPrimary", "attr",
            getContext().getPackageName());
        if (id != 0 && getContext().getTheme().resolveAttribute(id, value, true)
            && value.type >= TypedValue.TYPE_FIRST_COLOR_INT
            && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        return fallback;
    }

    private int dp(float value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }

    /** 选中项：0 首页 1 浏览器 2 AI 3 设置。 */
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
        invalidate();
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
        float radius = dp(28);
        // 玻璃主体：上亮下暗的竖向渐变
        int top = night ? 0x33FFFFFF : 0xD9FFFFFF;
        int bottom = night ? 0x1AFFFFFF : 0xB3FFFFFF;
        bodyPaint.setShader(new LinearGradient(0, rect.top, 0, rect.bottom,
            new int[]{top, bottom}, new float[]{0f, 1f}, Shader.TileMode.CLAMP));

        // 描边：左上高光 → 右下淡出
        borderPaint.setStyle(Paint.Style.STROKE);
        borderPaint.setStrokeWidth(dp(1.2f));
        borderPaint.setShader(new LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            new int[]{night ? 0x66FFFFFF : 0xFFFFFFFF, night ? 0x14FFFFFF : 0x40FFFFFF},
            null, Shader.TileMode.CLAMP));

        // 左上角柔光
        highlightPaint.setShader(new RadialGradient(
            rect.left + rect.width() * 0.35f, rect.top + dp(2),
            rect.width() * 0.55f,
            new int[]{night ? 0x2EFFFFFF : 0x66FFFFFF, 0x00FFFFFF},
            null, Shader.TileMode.CLAMP));

        // 轻量阴影：两层低透明度圆角矩形，避免 BlurMaskFilter 的软件绘制开销
        shadowPaint.setShader(null);
        shadowPaint.setColor(0x1F000000);

        pillPaint.setShader(null);
        pillPaint.setColor(withAlpha(primaryColor, night ? 46 : 38));

        clipPath.reset();
        clipPath.addRoundRect(rect, radius, radius, Path.Direction.CW);
    }

    private int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    @Override
    protected void onDraw(Canvas canvas) {
        float radius = dp(28);
        // 阴影（两层，开销很小）
        canvas.drawRoundRect(rect.left, rect.top + dp(5), rect.right, rect.bottom + dp(5),
            radius, radius, shadowPaint);
        shadowPaint.setColor(0x26000000);
        canvas.drawRoundRect(rect.left, rect.top + dp(2), rect.right, rect.bottom + dp(2),
            radius, radius, shadowPaint);

        // 玻璃主体
        canvas.save();
        canvas.clipPath(clipPath);
        canvas.drawRoundRect(rect, radius, radius, bodyPaint);
        canvas.drawRoundRect(rect, radius, radius, highlightPaint);

        // 选中胶囊
        if (selectedIndex >= 0 && selectedIndex < getChildCount()) {
            View item = getChildAt(selectedIndex);
            if (item.getWidth() > 0) {
                float pad = dp(2);
                RectF pill = new RectF(
                    getPaddingLeft() + item.getLeft() + pad,
                    getPaddingTop() + dp(2),
                    getPaddingLeft() + item.getRight() - pad,
                    getHeight() - getPaddingBottom() - dp(2));
                canvas.drawRoundRect(pill, dp(18), dp(18), pillPaint);
            }
        }
        canvas.restore();

        // 描边
        canvas.drawRoundRect(rect, radius, radius, borderPaint);

        super.onDraw(canvas);
    }
}
