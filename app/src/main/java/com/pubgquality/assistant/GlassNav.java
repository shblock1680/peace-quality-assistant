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
            MiuixNav.attach(activity, selected);
            return;
        }
        FrameLayout content = activity.findViewById(android.R.id.content);
        if (content == null || content.findViewById(R.id.glassBar) != null) {
            return;
        }

        // 底部留白加到滚动容器里，让根布局铺满窗口（壁纸/背景可以延伸到玻璃底栏下面）
        View scroll = findScroll(content);
        if (scroll != null) {
            scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(),
                scroll.getPaddingRight(), scroll.getPaddingBottom() + dp(activity, 96));
            // 允许内容滚进底部留白区域，玻璃底栏才能透出滚动的内容（设置页不透明的根因）
            if (scroll instanceof ViewGroup) {
                ((ViewGroup) scroll).setClipToPadding(false);
            }
        } else {
            for (int i = 0; i < content.getChildCount(); i++) {
                View child = content.getChildAt(i);
                child.setPadding(child.getPaddingLeft(), child.getPaddingTop(),
                    child.getPaddingRight(), child.getPaddingBottom() + dp(activity, 96));
                break;
            }
        }

        // 底栏改用 Backdrop Catalog 原版 LiquidBottomTabs（原库渲染）
        int fromTab = consumePendingFromTab();
        lastTab = selected;
        RealGlassNav.attachBar(activity, content, selected, fromTab);
    }

    /** 新页面创建时消费一次来源 tab；复用页面则在 onResume 中消费。 */
    public static int consumePendingFromTab() {
        int from = pendingFromTab;
        pendingFromTab = -1;
        return from;
    }

    public static void onGlassBarResumed(int selected) {
        lastTab = selected;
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
        open(activity, current + 1, true, true, false);
    }

    public static void prevWithOffset(Activity activity, int current) {
        if (current <= TAB_HOME) {
            return;
        }
        open(activity, current - 1, false, true, false);
    }

    /** 上一 tab（左右滑动用）。 */
    private static void open(Activity activity, int index) {
        open(activity, index, true, true);
    }

    /** 底栏点击使用短淡入，不做整页方向平移；方向平移只留给跟手滑动。 */
    public static void openTab(Activity activity, int index) {
        open(activity, index, true, false, false);
    }

    public static void open(Activity activity, int index, boolean forward, boolean withOffset) {
        open(activity, index, forward, withOffset, true);
    }

    private static void open(Activity activity, int index, boolean forward, boolean withOffset,
                             boolean animateExit) {
        lastTab = tabFor(activity);
        pendingFromTab = lastTab;
        switch (index) {
            case TAB_BROWSER:
                go(activity, BrowserActivity.class, forward, withOffset, animateExit);
                break;
            case TAB_AI:
                go(activity, ChatActivity.class, forward, withOffset, animateExit);
                break;
            case TAB_PROXY:
                go(activity, ProxyActivity.class, forward, withOffset, animateExit);
                break;
            case TAB_SETTINGS:
                go(activity, SettingsActivity.class, forward, withOffset, animateExit);
                break;
            case TAB_HOME:
            default:
                goHome(activity, animateExit, withOffset);
                break;
        }
    }

    private static int tabFor(Activity activity) {
        if (activity instanceof BrowserActivity) return TAB_BROWSER;
        if (activity instanceof ChatActivity) return TAB_AI;
        if (activity instanceof SettingsActivity) return TAB_SETTINGS;
        if (activity instanceof ProxyActivity) return TAB_PROXY;
        return TAB_HOME;
    }

    private static void go(Activity activity, Class<?> target, boolean forward, boolean withOffset,
                           boolean animateExit) {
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
            // 目标页准备好后，再同时驱动旧页退出和新页进入，避免慢创建时露出空背景。
            SwipePager.setPendingOffset(activity, target,
                forward ? (float) width : (float) -width);
        }
        activity.startActivity(intent);
        activity.overridePendingTransition(withOffset ? 0 : R.anim.nav_fade_in, 0);
    }

    private static void goHome(Activity activity, boolean animateExit, boolean withOffset) {
        if (activity instanceof MainActivity) {
            return;
        }
        Intent intent = new Intent(activity, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        if (withOffset) {
            SwipePager.setPendingOffset(activity, MainActivity.class,
                (float) -activity.getResources().getDisplayMetrics().widthPixels);
        }
        activity.startActivity(intent);
        activity.finish();
        activity.overridePendingTransition(withOffset ? 0 : R.anim.nav_fade_in, 0);
    }
}
