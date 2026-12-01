package com.pubgquality.assistant;

import android.app.Activity;
import android.content.Intent;
import android.os.Build;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/**
 * 跟手滑动切换：拖动时内容跟随手指移动，底栏保持不动；
 * 松手后按距离/速度决定是否翻页，翻页动画只作用于内容层。
 */
public final class SwipePager {

    public static final String EXTRA_SWIPE_IN = "swipe_in_offset";
    private static final float PAGE_RATIO = 0.22f;
    private static final int MIN_VELOCITY = 700;

    private final Activity activity;
    private final int currentTab;
    private final View content;
    private final View bar;
    private boolean startedOnBar;
    private final int[] barLoc = new int[2];

    private float downX;
    private float downY;
    private float lastX;
    private boolean dragging;
    private VelocityTracker tracker;
    private final int slop;

    private float dp(float v) {
        return v * activity.getResources().getDisplayMetrics().density;
    }

    private SwipePager(Activity activity, int currentTab) {
        this.activity = activity;
        this.currentTab = currentTab;
        FrameLayout root = activity.findViewById(android.R.id.content);
        View first = root.getChildAt(0);
        this.content = first;
        this.bar = root.getChildAt(root.getChildCount() - 1);
        this.slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        enterAnimation();
    }

    private void enterAnimation() {
        Intent intent = activity.getIntent();
        if (intent == null || !intent.hasExtra(EXTRA_SWIPE_IN)) {
            return;
        }
        float offset = intent.getFloatExtra(EXTRA_SWIPE_IN, 0f);
        intent.removeExtra(EXTRA_SWIPE_IN);
        content.setTranslationX(offset);
        content.post(() -> content.animate().translationX(0f).setDuration(180).start());
    }

    public static void install(Activity activity, int currentTab) {
        final SwipePager pager = new SwipePager(activity, currentTab);
        final android.view.Window.Callback original = activity.getWindow().getCallback();
        activity.getWindow().setCallback(new androidx.appcompat.view.WindowCallbackWrapper(original) {
            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                pager.onTouch(event);
                return super.dispatchTouchEvent(event);
            }
        });
    }

    /** 给目标页面设置入场偏移（翻页的方向感）。 */
    public static void putEntryOffset(Intent intent, boolean forward) {
        if (Build.VERSION.SDK_INT >= 21) {
            intent.putExtra(EXTRA_SWIPE_IN, 0f);
        }
    }

    private void onTouch(MotionEvent event) {
        if (content == null || bar == null) {
            return;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                downX = event.getRawX();
                downY = event.getRawY();
                lastX = downX;
                dragging = false;
                bar.getLocationOnScreen(barLoc);
                startedOnBar = downY >= barLoc[1] - dp(6) && downY <= barLoc[1] + bar.getHeight() + dp(6);
                if (tracker == null) {
                    tracker = VelocityTracker.obtain();
                }
                tracker.clear();
                tracker.addMovement(event);
                break;
            case MotionEvent.ACTION_MOVE:
                if (tracker != null) {
                    tracker.addMovement(event);
                }
                float x = event.getRawX();
                float y = event.getRawY();
                float dx = x - downX;
                float dy = y - downY;
                if (!startedOnBar && !dragging && Math.abs(dx) > slop && Math.abs(dx) > Math.abs(dy) * 1.3f
                    && Math.abs(dx) < content.getWidth() * 0.95f) {
                    dragging = true;
                }
                if (dragging) {
                    float width = content.getWidth();
                    float damped = dx;
                    if (damped > width) {
                        damped = width;
                    } else if (damped < -width) {
                        damped = -width;
                    }
                    content.setTranslationX(damped);
                }
                lastX = x;
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (startedOnBar) {
                    startedOnBar = false;
                    float barDx = event.getRawX() - downX;
                    float barVx = 0f;
                    if (tracker != null) {
                        tracker.computeCurrentVelocity(1000);
                        barVx = tracker.getXVelocity();
                        tracker.recycle();
                        tracker = null;
                    }
                    if (barDx < -dp(40) || barVx < -600) {
                        GlassNav.next(activity, currentTab);
                    } else if (barDx > dp(40) || barVx > 600) {
                        GlassNav.prev(activity, currentTab);
                    }
                    break;
                }
                if (!dragging) {
                    if (tracker != null) {
                        tracker.recycle();
                        tracker = null;
                    }
                    break;
                }
                float totalDx = event.getRawX() - downX;
                float velocityX = 0f;
                if (tracker != null) {
                    tracker.computeCurrentVelocity(1000);
                    velocityX = tracker.getXVelocity();
                    tracker.recycle();
                    tracker = null;
                }
                float width = content.getWidth();
                boolean goNext = totalDx < -width * PAGE_RATIO || velocityX < -MIN_VELOCITY;
                boolean goPrev = totalDx > width * PAGE_RATIO || velocityX > MIN_VELOCITY;
                dragging = false;
                if (Math.abs(totalDx) < width * PAGE_RATIO && Math.abs(velocityX) < MIN_VELOCITY) {
                    content.animate().translationX(0f).setDuration(160).start();
                    break;
                }
                if (goNext) {
                    content.setTranslationX(0f);
                    GlassNav.nextWithOffset(activity, currentTab);
                } else if (goPrev) {
                    content.setTranslationX(0f);
                    GlassNav.prevWithOffset(activity, currentTab);
                } else {
                    content.animate().translationX(0f).setDuration(160).start();
                }
                break;
            default:
                break;
        }
    }
}
