package com.pubgquality.assistant;

import android.app.Activity;
import android.content.Intent;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;

/** 把液态玻璃底栏挂到任意 Activity 上，并处理 tab 跳转。 */
public final class GlassNav {

    public static final int TAB_HOME = 0;
    public static final int TAB_BROWSER = 1;
    public static final int TAB_AI = 2;
    public static final int TAB_SETTINGS = 3;
    public static final int TAB_PROXY = 4;

    /** 上一次停留的 tab，用于胶囊滑动动画。 */
    private static int lastTab = -1;
    private static int pendingFromTab = -1;

    private GlassNav() {
    }

    public static void attach(Activity activity, int selected) {
        if (!ThemeUtil.isGlassStyle(activity)) {
            return;
        }
        FrameLayout content = activity.findViewById(android.R.id.content);
        if (content == null || content.findViewById(R.id.glassBar) != null) {
            return;
        }
        View bar = activity.getLayoutInflater().inflate(R.layout.view_glass_bar, content, false);
        FrameLayout.LayoutParams params = new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, dp(activity, 66));
        params.gravity = Gravity.BOTTOM;
        params.setMargins(dp(activity, 16), 0, dp(activity, 16), dp(activity, 14));
        content.addView(bar, params);

        // 底部留白加到滚动容器里，让根布局铺满窗口（壁纸/背景可以延伸到玻璃底栏下面）
        View scroll = findScroll(content);
        if (scroll != null) {
            scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(),
                scroll.getPaddingRight(), scroll.getPaddingBottom() + dp(activity, 96));
        } else {
            for (int i = 0; i < content.getChildCount(); i++) {
                View child = content.getChildAt(i);
                if (child == bar) {
                    continue;
                }
                child.setPadding(child.getPaddingLeft(), child.getPaddingTop(),
                    child.getPaddingRight(), child.getPaddingBottom() + dp(activity, 96));
                break;
            }
        }

        final GlassBar glassBar = (GlassBar) bar;
        glassBar.setBackdropSource(content.getChildAt(0));
        glassBar.setFromIndex(pendingFromTab);
        pendingFromTab = -1;
        glassBar.setSelectedIndex(selected);
        lastTab = selected;
        for (int i = 0; i < glassBar.getChildCount(); i++) {
            final int index = i;
            glassBar.getChildAt(i).setOnClickListener(v -> {
                glassBar.jelly(index);
                pendingFromTab = selected;
                lastTab = selected;
                open(activity, index, index > selected, index != selected);
            });
        }
        glassBar.setOnSwipeListener(direction -> {
            int target = selected + (direction < 0 ? 1 : -1);
            if (target < 0 || target > TAB_PROXY) {
                return;
            }
            pendingFromTab = selected;
            lastTab = selected;
            open(activity, target, direction < 0, true);
        });
    }

    private static View findScroll(View root) {
        if (root instanceof androidx.core.widget.NestedScrollView || root instanceof android.widget.ScrollView) {
            return root;
        }
        if (root instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findScroll(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    private static int dp(Activity activity, float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    /** 下一 tab（左右滑动用）。 */
    public static void next(Activity activity, int current) {
        if (current >= TAB_PROXY) {
            return;
        }
        open(activity, current + 1, true, true);
    }

    public static void prev(Activity activity, int current) {
        if (current <= TAB_HOME) {
            return;
        }
        open(activity, current - 1, false, true);
    }

    /** 跟手翻页：带入场偏移。 */
    public static void nextWithOffset(Activity activity, int current) {
        if (current >= TAB_PROXY) {
            return;
        }
        open(activity, current + 1, true, true);
    }

    public static void prevWithOffset(Activity activity, int current) {
        if (current <= TAB_HOME) {
            return;
        }
        open(activity, current - 1, false, true);
    }

    /** 上一 tab（左右滑动用）。 */
    private static void open(Activity activity, int index) {
        open(activity, index, true, true);
    }

    private static void open(Activity activity, int index, boolean forward, boolean withOffset) {
        switch (index) {
            case TAB_BROWSER:
                go(activity, BrowserActivity.class, forward, withOffset);
                break;
            case TAB_AI:
                go(activity, ChatActivity.class, forward, withOffset);
                break;
            case TAB_PROXY:
                go(activity, ProxyActivity.class, forward, withOffset);
                break;
            case TAB_SETTINGS:
                go(activity, SettingsActivity.class, forward, withOffset);
                break;
            case TAB_HOME:
            default:
                goHome(activity);
                break;
        }
    }

    private static void go(Activity activity, Class<?> target, boolean forward, boolean withOffset) {
        if (activity.getClass() == target) {
            return;
        }
        Intent intent = new Intent(activity, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        if (withOffset) {
            int width = activity.getWindow().getDecorView().getWidth();
            if (width <= 0) {
                width = activity.getResources().getDisplayMetrics().widthPixels;
            }
            SwipePager.setPendingOffset(forward ? (float) width : (float) -width);
        }
        activity.startActivity(intent);
        activity.overridePendingTransition(0, 0);
    }

    private static void goHome(Activity activity) {
        if (activity instanceof MainActivity) {
            return;
        }
        Intent intent = new Intent(activity, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        SwipePager.setPendingOffset((float) -activity.getResources().getDisplayMetrics().widthPixels);
        activity.startActivity(intent);
        activity.finish();
        activity.overridePendingTransition(0, 0);
    }
}
