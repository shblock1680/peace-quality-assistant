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

    private GlassNav() {
    }

    public static void attach(Activity activity, int selected) {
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

        // 内容底部留出底栏高度，避免被遮住
        for (int i = 0; i < content.getChildCount(); i++) {
            View child = content.getChildAt(i);
            if (child == bar) {
                continue;
            }
            child.setPadding(child.getPaddingLeft(), child.getPaddingTop(),
                child.getPaddingRight(), child.getPaddingBottom() + dp(activity, 96));
            break;
        }

        final GlassBar glassBar = (GlassBar) bar;
        glassBar.setSelectedIndex(selected);
        for (int i = 0; i < glassBar.getChildCount(); i++) {
            final int index = i;
            glassBar.getChildAt(i).setOnClickListener(v -> open(activity, index));
        }
    }

    private static int dp(Activity activity, float value) {
        return Math.round(value * activity.getResources().getDisplayMetrics().density);
    }

    /** 下一 tab（左右滑动用）。 */
    public static void next(Activity activity, int current) {
        open(activity, (current + 1) % 4, true);
    }

    /** 上一 tab（左右滑动用）。 */
    public static void prev(Activity activity, int current) {
        open(activity, (current + 3) % 4, false);
    }

    private static void open(Activity activity, int index) {
        open(activity, index, true);
    }

    private static void open(Activity activity, int index, boolean forward) {
        switch (index) {
            case TAB_BROWSER:
                go(activity, BrowserActivity.class, forward);
                break;
            case TAB_AI:
                go(activity, ChatActivity.class, forward);
                break;
            case TAB_SETTINGS:
                go(activity, SettingsActivity.class, forward);
                break;
            case TAB_HOME:
            default:
                goHome(activity);
                break;
        }
    }

    private static void go(Activity activity, Class<?> target, boolean forward) {
        if (activity.getClass() == target) {
            return;
        }
        Intent intent = new Intent(activity, target);
        intent.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT);
        activity.startActivity(intent);
        activity.overridePendingTransition(
            forward ? R.anim.slide_in_right : R.anim.slide_in_left,
            forward ? R.anim.slide_out_left : R.anim.slide_out_right);
    }

    private static void goHome(Activity activity) {
        if (activity instanceof MainActivity) {
            return;
        }
        Intent intent = new Intent(activity, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        activity.startActivity(intent);
        activity.finish();
        activity.overridePendingTransition(R.anim.slide_in_left, R.anim.slide_out_right);
    }
}
