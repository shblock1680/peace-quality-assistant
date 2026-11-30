package com.pubgquality.assistant;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.View;

/** 新手引导的遮罩：整屏压暗，在目标控件位置挖一个圆角高亮框。 */
public class TourHoleView extends View {

    private final Paint dim = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Paint border = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF hole = new RectF();
    private boolean hasHole;

    public TourHoleView(Context context) {
        super(context);
        init();
    }

    public TourHoleView(Context context, AttributeSet attrs) {
        super(context, attrs);
        init();
    }

    private void init() {
        dim.setColor(0xCC0B0F14);
        border.setStyle(Paint.Style.STROKE);
        border.setStrokeWidth(getResources().getDisplayMetrics().density * 2f);
        border.setColor(0xFFFFB74D);
    }

    public void highlight(RectF rect) {
        hole.set(rect);
        hasHole = true;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (!hasHole) {
            canvas.drawRect(0, 0, getWidth(), getHeight(), dim);
            return;
        }
        float radius = getResources().getDisplayMetrics().density * 14f;
        // 先画全屏，再挖洞（PorterDuff.CLEAR）
        canvas.saveLayer(0, 0, getWidth(), getHeight(), null);
        canvas.drawRect(0, 0, getWidth(), getHeight(), dim);
        Paint clear = new Paint(Paint.ANTI_ALIAS_FLAG);
        clear.setXfermode(new android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR));
        canvas.drawRoundRect(hole, radius, radius, clear);
        canvas.restore();
        border.setColor(resolveAccent());
        canvas.drawRoundRect(hole, radius, radius, border);
    }

    private int resolveAccent() {
        android.util.TypedValue value = new android.util.TypedValue();
        if (getContext().getTheme().resolveAttribute(android.R.attr.colorAccent, value, true)) {
            return value.data;
        }
        return 0xFFFFB74D;
    }
}
