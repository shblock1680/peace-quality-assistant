package com.pubgquality.assistant;

import android.app.Activity;
import android.view.GestureDetector;
import android.view.MotionEvent;
import android.view.View;

/** 左右滑动切换页面：只监听，不拦截子 View 的点击/滚动。 */
public final class SwipeNav {

    private static final int MIN_DISTANCE_DP = 64;
    private static final int MIN_VELOCITY_DP = 240;

    private SwipeNav() {
    }

    public static GestureDetector detector(Activity activity, Runnable onNext, Runnable onPrev) {
        float density = activity.getResources().getDisplayMetrics().density;
        final int minDistance = Math.round(MIN_DISTANCE_DP * density);
        final int minVelocity = Math.round(MIN_VELOCITY_DP * density);
        final GestureDetector detector = new GestureDetector(activity,
            new GestureDetector.SimpleOnGestureListener() {
                @Override
                public boolean onDown(MotionEvent e) {
                    return true;
                }

                @Override
                public boolean onFling(MotionEvent e1, MotionEvent e2, float velocityX, float velocityY) {
                    if (e1 == null || e2 == null) {
                        return false;
                    }
                    float dx = e2.getX() - e1.getX();
                    float dy = e2.getY() - e1.getY();
                    if (Math.abs(dx) < minDistance || Math.abs(dx) < Math.abs(dy) * 1.6f
                        || Math.abs(velocityX) < minVelocity) {
                        return false;
                    }
                    if (dx < 0) {
                        onNext.run();
                    } else {
                        onPrev.run();
                    }
                    return true;
                }
            });
        return detector;
    }

    /** 兼容旧调用：挂到某个 View 上（Activity 层拦截更可靠）。 */
    public static void attach(Activity activity, View target, Runnable onNext, Runnable onPrev) {
        if (target == null) {
            return;
        }
        final GestureDetector detector = detector(activity, onNext, onPrev);
        target.setOnTouchListener((v, event) -> {
            detector.onTouchEvent(event);
            return false;
        });
    }
}
