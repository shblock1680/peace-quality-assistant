package com.pubgquality.assistant;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 跟手滑动切换：拖动时内容跟随手指移动，底栏保持不动；
 * 松手后按距离/速度决定是否翻页，翻页动画只作用于内容层。
 */
public final class SwipePager {

    public static final String EXTRA_SWIPE_IN = "swipe_in_offset";

    private static final class PendingOffset {
        final Activity source;
        final float value;
        final boolean animateSource;

        PendingOffset(Activity source, float value, boolean animateSource) {
            this.source = source;
            this.value = value;
            this.animateSource = animateSource;
        }
    }

    private static final Map<Class<?>, PendingOffset> PENDING_OFFSETS = new HashMap<>();
    private static final float PAGE_RATIO = 0.22f;
    private static final int MIN_VELOCITY = 700;
    private static final int ENTER_DURATION_MS = 230;
    private static final int EXIT_DURATION_MS = 230;
    private static final int EXIT_START_DELAY_MS = 32;
    private static final int SETTLE_DURATION_MS = 180;
    private static final Map<Activity, SwipePager> PAGERS =
        Collections.synchronizedMap(new WeakHashMap<>());

    private final Activity activity;
    private final int currentTab;
    private final View content;
    private final View bar;
    private boolean startedOnBar;
    private final int[] barLoc = new int[2];

    private float downX;
    private float downY;
    private boolean dragging;
    private boolean navigating;
    private boolean capturePaused;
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
    }

    /** 在 onResume 统一播放入场动画，Activity 被复用时也不会直接跳变。 */
    public static void register(Application application) {
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(Activity activity) {
                SwipePager pager = PAGERS.get(activity);
                if (pager != null) {
                    pager.onResume();
                }
            }

            @Override public void onActivityCreated(Activity activity, Bundle state) { }
            @Override public void onActivityStarted(Activity activity) { }
            @Override public void onActivityPaused(Activity activity) { }
            @Override public void onActivityStopped(Activity activity) { }
            @Override public void onActivitySaveInstanceState(Activity activity, Bundle state) { }
            @Override public void onActivityDestroyed(Activity activity) { }
        });
    }

    private void onResume() {
        navigating = false;
        resumeGlassCapture();
        enterAnimation();
    }

    private void enterAnimation() {
        PendingOffset pending = consumePendingOffset(activity.getClass());
        float offset = pending != null ? pending.value : 0f;
        if (content == null) {
            return;
        }
        if (offset == 0f) {
            // 系统返回等非翻页入口没有目标页偏移，直接复位上次滑出的旧页。
            content.animate().cancel();
            content.setTranslationX(0f);
            return;
        }
        // 新页已经就绪，此刻才同时启动旧页退出；即使 Activity 创建较慢也不会先露出空背景。
        if (pending.animateSource) {
            SwipePager sourcePager = PAGERS.get(pending.source);
            if (sourcePager != null && sourcePager != this) {
                sourcePager.exitPage(offset > 0f, () -> { });
            }
        }
        content.animate().cancel();
        pauseGlassCapture();
        content.setTranslationX(offset);
        // 下一帧直接开始，不再空等 50ms；动画期间暂停昂贵的整页软件抓帧。
        content.postOnAnimation(() -> {
            if (activity.isDestroyed() || navigating) {
                return;
            }
            content.animate()
                .translationX(0f)
                .setDuration(ENTER_DURATION_MS)
                .setInterpolator(new DecelerateInterpolator(1.5f))
                .withEndAction(this::scheduleGlassCaptureResume)
                .start();
        });
    }

    private void pauseGlassCapture() {
        if (!capturePaused) {
            capturePaused = true;
            RealGlassNav.setSwipeCapturePaused(activity, true);
        }
    }

    private void resumeGlassCapture() {
        if (capturePaused) {
            capturePaused = false;
            RealGlassNav.setSwipeCapturePaused(activity, false);
        }
    }

    private void scheduleGlassCaptureResume() {
        // 动画结束后再留 120ms 给首屏稳定，避免抓帧长帧紧跟动画尾帧。
        content.postDelayed(() -> {
            if (!dragging && !navigating && Math.abs(content.getTranslationX()) < 1f) {
                resumeGlassCapture();
            }
        }, 120);
    }

    public static void install(Activity activity, int currentTab) {
        final SwipePager pager = new SwipePager(activity, currentTab);
        PAGERS.put(activity, pager);
        final android.view.Window.Callback original = activity.getWindow().getCallback();
        activity.getWindow().setCallback(new androidx.appcompat.view.WindowCallbackWrapper(original) {
            private boolean childCancelled;

            @Override
            public boolean dispatchTouchEvent(MotionEvent event) {
                if (event.getActionMasked() == MotionEvent.ACTION_DOWN) {
                    childCancelled = false;
                }
                boolean handled = pager.onTouch(event);
                if (handled) {
                    // 子 View 已收到 DOWN；横滑成立时补发 CANCEL，避免松手误点按钮。
                    if (!childCancelled && event.getActionMasked() == MotionEvent.ACTION_MOVE) {
                        MotionEvent cancel = MotionEvent.obtain(event);
                        cancel.setAction(MotionEvent.ACTION_CANCEL);
                        super.dispatchTouchEvent(cancel);
                        cancel.recycle();
                        childCancelled = true;
                    }
                    return true;
                }
                return super.dispatchTouchEvent(event);
            }
        });
    }

    /** 给指定目标页面保存方向及来源页，目标页恢复时统一消费。 */
    public static synchronized void setPendingOffset(Activity source, Class<?> target,
                                                      float offset, boolean animateSource) {
        PENDING_OFFSETS.put(target, new PendingOffset(source, offset, animateSource));
    }

    private static synchronized PendingOffset consumePendingOffset(Class<?> target) {
        return PENDING_OFFSETS.remove(target);
    }

    public static void putEntryOffset(Intent intent, boolean forward) {
        if (Build.VERSION.SDK_INT >= 21) {
            intent.putExtra(EXTRA_SWIPE_IN, 0f);
        }
    }

    private void settleBack() {
        content.animate()
            .translationX(0f)
            .setDuration(SETTLE_DURATION_MS)
            .setInterpolator(new DecelerateInterpolator(1.4f))
            .withEndAction(this::scheduleGlassCaptureResume)
            .start();
    }

    private void changePage(boolean forward) {
        exitPage(forward, () -> {
            if (forward) {
                GlassNav.nextWithOffset(activity, currentTab);
            } else {
                GlassNav.prevWithOffset(activity, currentTab);
            }
        });
    }

    private void exitPage(boolean forward, Runnable launch) {
        if (navigating) {
            return;
        }
        navigating = true;
        dragging = false;
        if (content == null) {
            launch.run();
            return;
        }
        content.animate().cancel();
        pauseGlassCapture();
        float width = content.getWidth();
        if (width <= 0f) {
            launch.run();
            return;
        }
        // 旧页保持当前位置并继续滑出，新页从相反侧进入，方向始终一致。
        content.animate()
            .translationX(forward ? -width : width)
            .setDuration(EXIT_DURATION_MS)
            .setInterpolator(new DecelerateInterpolator(1.3f))
            .start();
        // 给旧页动画两个绘制帧，再启动新页，避免 Activity 切换吞掉整个滑出过程。
        content.postDelayed(launch, EXIT_START_DELAY_MS);
    }

    private boolean onTouch(MotionEvent event) {
        if (content == null || bar == null) {
            return false;
        }
        if (navigating) {
            return true;
        }
        boolean wasDragging = dragging;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                content.animate().cancel();
                resumeGlassCapture();
                downX = event.getRawX();
                downY = event.getRawY();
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
                    content.animate().cancel();
                    pauseGlassCapture();
                }
                if (dragging) {
                    float width = content.getWidth();
                    float damped = dx;
                    // 首页右滑、末页左滑使用阻尼，避免把内容拖出后才发现没有下一页。
                    if ((currentTab == GlassNav.TAB_HOME && damped > 0f)
                        || (currentTab == GlassNav.TAB_PROXY && damped < 0f)) {
                        damped *= 0.28f;
                    }
                    if (damped > width) {
                        damped = width;
                    } else if (damped < -width) {
                        damped = -width;
                    }
                    content.setTranslationX(damped);
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                if (startedOnBar) {
                    startedOnBar = false;
                    if (tracker != null) {
                        tracker.recycle();
                        tracker = null;
                    }
                    break; // 底栏手势交给 GlassBar 处理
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
                if (event.getActionMasked() == MotionEvent.ACTION_CANCEL) {
                    settleBack();
                } else if (goNext && currentTab < GlassNav.TAB_PROXY) {
                    changePage(true);
                } else if (goPrev && currentTab > GlassNav.TAB_HOME) {
                    changePage(false);
                } else {
                    settleBack();
                }
                break;
            default:
                break;
        }
        // ACTION_UP 已把 dragging 归零，wasDragging 确保最后的 UP 不会落到按钮上。
        return wasDragging || dragging || navigating;
    }
}
