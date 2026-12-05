package com.pubgquality.assistant;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.os.Build;
import android.os.Bundle;
import android.view.MotionEvent;
import android.view.VelocityTracker;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.animation.DecelerateInterpolator;
import android.widget.FrameLayout;
import android.widget.ImageView;

import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * 跟手滑动切换：内容跟随手指，底栏固定在窗口层。
 * 松手后先准备目标 Activity，再在同一过渡层中同步移动旧页快照和新页，
 * 避免旧页先退出、目标页尚未就绪时露出空背景。
 */
public final class SwipePager {

    public static final String EXTRA_SWIPE_IN = "swipe_in_offset";
    private static final float CAPTURE_SCALE = 0.5f;

    private static final class PendingOffset {
        final float value;
        final float sourceValue;
        final Bitmap sourceSnapshot;
        final SwipePager sourcePager;

        PendingOffset(float baseValue, float sourceValue, Bitmap sourceSnapshot, SwipePager sourcePager) {
            // 旧页停在 sourceValue，新页与它相邻，首帧不会跳方向或留缝。
            this.value = baseValue + sourceValue;
            this.sourceValue = sourceValue;
            this.sourceSnapshot = sourceSnapshot;
            this.sourcePager = sourcePager;
        }
    }

    private static final Map<Class<?>, PendingOffset> PENDING_OFFSETS = new HashMap<>();
    private static final float PAGE_RATIO = 0.22f;
    private static final int MIN_VELOCITY = 700;
    private static final int ENTER_DURATION_MS = 200;
    private static final int SETTLE_DURATION_MS = 170;
    private static final Map<Activity, SwipePager> PAGERS =
        Collections.synchronizedMap(new WeakHashMap<>());

    private final Activity activity;
    private final int currentTab;
    private final FrameLayout root;
    private final View content;
    private final View bar;
    private boolean startedOnBar;
    private final int[] barLoc = new int[2];

    private float downX;
    private float downY;
    private boolean dragging;
    private boolean tracking;
    private boolean navigating;
    private boolean capturePaused;
    private VelocityTracker tracker;
    private final int slop;
    private PendingOffset pendingEntry;
    private ImageView entryPreview;

    private float dp(float v) {
        return v * activity.getResources().getDisplayMetrics().density;
    }

    private SwipePager(Activity activity, int currentTab) {
        this.activity = activity;
        this.currentTab = currentTab;
        this.root = activity.findViewById(android.R.id.content);
        this.content = root.getChildAt(0);
        View glassBar = root.findViewById(R.id.glassBar);
        this.bar = glassBar != null ? glassBar : root.getChildAt(root.getChildCount() - 1);
        this.slop = ViewConfiguration.get(activity).getScaledTouchSlop();
        // 新 Activity 必须在第一帧之前摆到正确方向，不能等 onResume 后再跳一次。
        prepareEntryAnimation();
    }

    /** 在恢复前确定入场位置，在恢复后统一播放新旧页动画。 */
    public static void register(Application application) {
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityPreResumed(Activity activity) {
                SwipePager pager = PAGERS.get(activity);
                if (pager != null) {
                    pager.prepareEntryAnimation();
                }
            }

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
        // API 26–28 没有 pre-resume 回调，这里仍保留兼容准备路径。
        prepareEntryAnimation();
        if (pendingEntry != null) {
            pauseGlassCapture();
        } else {
            resumeGlassCapture();
        }
        enterAnimation();
    }

    private void prepareEntryAnimation() {
        if (content == null || pendingEntry != null) {
            return;
        }
        PendingOffset pending = consumePendingOffset(activity.getClass());
        if (pending == null) {
            return;
        }
        pendingEntry = pending;
        content.animate().cancel();
        // 目标页始终完整就位，旧页快照在它上面滑出；不会再把尚未绘制的目标页移到屏外。
        content.setTranslationX(0f);
        removeEntryPreview();
        if (pending.sourceSnapshot != null) {
            ImageView preview = new ImageView(activity);
            preview.setImageBitmap(pending.sourceSnapshot);
            preview.setScaleType(ImageView.ScaleType.FIT_XY);
            preview.setClickable(false);
            preview.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO);
            FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT
            );
            // 快照位于目标内容之上、固定底栏之下，目标内容从另一侧直接显露。
            int barIndex = root.indexOfChild(bar);
            root.addView(preview, barIndex > 0 ? barIndex : root.getChildCount(), params);
            preview.setTranslationX(pending.sourceValue);
            entryPreview = preview;
        }
        pinBar();
        // 非首页页面通过 REORDER_TO_FRONT 保留旧 Activity。等到新栏即将首次绘制时，
        // 再隐藏旧栏：加载阶段旧栏不动，交接后新栏不动，中间既不重叠也不闪空。
        if (pending.sourcePager != null && pending.sourcePager != this && bar != null) {
            bar.getViewTreeObserver().addOnPreDrawListener(new android.view.ViewTreeObserver.OnPreDrawListener() {
                @Override
                public boolean onPreDraw() {
                    bar.getViewTreeObserver().removeOnPreDrawListener(this);
                    pending.sourcePager.hideBarForHandoff();
                    return true;
                }
            });
        }
    }

    private void enterAnimation() {
        final PendingOffset pending = pendingEntry;
        pendingEntry = null;
        if (content == null) {
            return;
        }
        if (pending == null) {
            // 系统返回等非翻页入口没有目标页偏移，直接复位上次滑出的旧页。
            content.animate().cancel();
            content.setTranslationX(0f);
            removeEntryPreview();
            pinBar();
            return;
        }

        pauseGlassCapture();
        content.setTranslationX(0f);
        final ImageView preview = entryPreview;
        if (preview != null) {
            preview.animate().cancel();
            preview.setTranslationX(pending.sourceValue);
        }
        pinBar();
        content.postOnAnimation(() -> {
            if (activity.isDestroyed()) {
                return;
            }
            float width = content.getWidth();
            if (preview != null && width > 0f) {
                preview.animate()
                    .translationX(pending.value > 0f ? -width : width)
                    .setDuration(ENTER_DURATION_MS)
                    .setInterpolator(new DecelerateInterpolator(1.35f))
                    .withEndAction(() -> {
                        removeEntryPreview();
                        pinBar();
                        scheduleGlassCaptureResume();
                    })
                    .start();
            } else {
                removeEntryPreview();
                scheduleGlassCaptureResume();
            }
        });
    }

    private void removeEntryPreview() {
        if (entryPreview != null) {
            entryPreview.animate().cancel();
            root.removeView(entryPreview);
            entryPreview = null;
        }
    }

    private void pinBar() {
        if (bar != null) {
            // 页面手势只改变 content；底栏永远保持窗口原位置。
            // 页面重新显示时恢复可见，撤销上一次 Activity 交接时的隐藏。
            bar.setVisibility(View.VISIBLE);
            bar.setTranslationX(0f);
        }
    }

    private void hideBarForHandoff() {
        if (bar != null) {
            bar.setTranslationX(0f);
            bar.setVisibility(View.INVISIBLE);
        }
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
        content.postDelayed(() -> {
            if (!dragging && !navigating && Math.abs(content.getTranslationX()) < 1f) {
                resumeGlassCapture();
            }
        }, 80);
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

    /** 捕获旧页并给目标页保存相邻位置；目标页首帧前消费。 */
    public static void setPendingOffset(Activity source, Class<?> target, float baseOffset) {
        SwipePager sourcePager = PAGERS.get(source);
        float sourceOffset = 0f;
        Bitmap snapshot = null;
        if (sourcePager != null && sourcePager.content != null) {
            sourceOffset = sourcePager.content.getTranslationX();
            snapshot = sourcePager.capturePage();
        }
        synchronized (SwipePager.class) {
            PENDING_OFFSETS.put(target, new PendingOffset(baseOffset, sourceOffset, snapshot, sourcePager));
        }
    }

    private static synchronized PendingOffset consumePendingOffset(Class<?> target) {
        return PENDING_OFFSETS.remove(target);
    }

    private Bitmap capturePage() {
        int width = content.getWidth();
        int height = content.getHeight();
        if (width <= 0 || height <= 0) {
            return null;
        }
        try {
            Bitmap bitmap = Bitmap.createBitmap(
                Math.max(1, Math.round(width * CAPTURE_SCALE)),
                Math.max(1, Math.round(height * CAPTURE_SCALE)),
                Bitmap.Config.ARGB_8888
            );
            Canvas canvas = new Canvas(bitmap);
            canvas.scale(CAPTURE_SCALE, CAPTURE_SCALE);
            content.draw(canvas);
            return bitmap;
        } catch (Throwable ignored) {
            return null;
        }
    }

    public static void putEntryOffset(Intent intent, boolean forward) {
        if (Build.VERSION.SDK_INT >= 21) {
            intent.putExtra(EXTRA_SWIPE_IN, 0f);
        }
    }

    private void settleBack() {
        pinBar();
        content.animate()
            .translationX(0f)
            .setDuration(SETTLE_DURATION_MS)
            .setInterpolator(new DecelerateInterpolator(1.4f))
            .withEndAction(this::scheduleGlassCaptureResume)
            .start();
    }

    private void changePage(boolean forward) {
        if (navigating) {
            return;
        }
        navigating = true;
        dragging = false;
        if (content != null) {
            content.animate().cancel();
            // 新 Activity 加载期间旧页必须完整覆盖窗口；若停在拖开的位置，等待首帧时会露出底色。
            // 目标页就绪后再将其快照按原方向单向滑出，不在加载阶段反向播放动画。
            content.setTranslationX(0f);
            pauseGlassCapture();
            pinBar();
        }
        // 立即准备目标页，加载期间保留完整旧页，不再先滑走并露出空背景。
        if (forward) {
            GlassNav.nextWithOffset(activity, currentTab);
        } else {
            GlassNav.prevWithOffset(activity, currentTab);
        }
    }

    private boolean onTouch(MotionEvent event) {
        if (content == null || bar == null) {
            return false;
        }
        if (navigating) {
            return true;
        }
        // Activity 在一次长滑中途接管窗口时，忽略上一窗口残留的 MOVE / UP，
        // 否则新页会把同一手势再次识别成翻页并连续跳过多个标签。
        if (event.getActionMasked() != MotionEvent.ACTION_DOWN && !tracking) {
            return false;
        }
        boolean wasDragging = dragging;
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                tracking = true;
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
                pinBar();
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
                    pinBar();
                }
                break;
            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                tracking = false;
                if (startedOnBar) {
                    startedOnBar = false;
                    if (tracker != null) {
                        tracker.recycle();
                        tracker = null;
                    }
                    break; // 底栏手势交给玻璃组件处理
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
