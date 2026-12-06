package com.pubgquality.assistant;

import android.app.Activity;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

/** 模板同款的普通 Miuix NavigationBar：固定、等宽、无玻璃和模糊。 */
public final class MiuixNav {
    private static final int HEIGHT_DP = 64;

    private MiuixNav() {
    }

    public static void attach(Activity activity, int selected) {
        FrameLayout content = activity.findViewById(android.R.id.content);
        if (content == null || content.findViewById(R.id.miuixNavRoot) != null) {
            return;
        }
        reserveSpace(activity, content);

        FrameLayout bar = new FrameLayout(activity);
        bar.setId(R.id.miuixNavRoot);
        bar.setTag("miuix_navigation");
        bar.setElevation(0);
        bar.setBackgroundColor(StyleKit.surface(activity));
        View divider = new View(activity);
        divider.setBackgroundColor(StyleKit.outline(activity));
        bar.addView(divider, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 1, Gravity.TOP));

        LinearLayout row = new LinearLayout(activity);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER);
        bar.addView(row, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        addItem(activity, row, R.id.miuixTabHome, "主页", R.drawable.ic_tab_home,
            GlassNav.TAB_HOME, selected == GlassNav.TAB_HOME);
        addItem(activity, row, R.id.miuixTabAi, "AI", R.drawable.ic_tab_ai,
            GlassNav.TAB_AI, selected == GlassNav.TAB_AI);
        addItem(activity, row, R.id.miuixTabBrowser, "浏览器", R.drawable.ic_tab_browser,
            GlassNav.TAB_BROWSER, selected == GlassNav.TAB_BROWSER);
        addItem(activity, row, R.id.miuixTabProxy, "代理", R.drawable.ic_tab_proxy,
            GlassNav.TAB_PROXY, selected == GlassNav.TAB_PROXY);
        addItem(activity, row, R.id.miuixTabSettings, "设置", R.drawable.ic_tab_settings,
            GlassNav.TAB_SETTINGS, selected == GlassNav.TAB_SETTINGS);
        content.addView(bar, new FrameLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, StyleKit.dp(activity, HEIGHT_DP), Gravity.BOTTOM));
    }

    private static void addItem(Activity activity, LinearLayout parent, int id, String label,
                                int icon, int tab, boolean selected) {
        LinearLayout item = new LinearLayout(activity);
        item.setId(id);
        item.setOrientation(LinearLayout.VERTICAL);
        item.setGravity(Gravity.CENTER_HORIZONTAL | Gravity.TOP);
        item.setPadding(0, StyleKit.dp(activity, 8), 0, StyleKit.dp(activity, 8));
        item.setClickable(true);
        item.setFocusable(true);
        item.setContentDescription(label);
        int baseTint = StyleKit.navText(activity);
        int tint = selected ? baseTint : (baseTint & 0x00FFFFFF) | 0x66000000;

        ImageView glyph = new ImageView(activity);
        glyph.setImageResource(icon);
        glyph.setImageTintList(ColorStateList.valueOf(tint));
        glyph.setContentDescription(label);
        item.addView(glyph, new LinearLayout.LayoutParams(
            StyleKit.dp(activity, 26), StyleKit.dp(activity, 26)));

        TextView text = new TextView(activity);
        text.setText(label);
        text.setTextSize(12);
        text.setTypeface(android.graphics.Typeface.defaultFromStyle(
            selected ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL));
        text.setTextColor(tint);
        text.setGravity(Gravity.CENTER);
        text.setMaxLines(1);
        LinearLayout.LayoutParams textLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        item.addView(text, textLp);
        item.setOnClickListener(v -> GlassNav.openTab(activity, tab));
        parent.addView(item, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.MATCH_PARENT, 1f));
    }

    private static void reserveSpace(Activity activity, FrameLayout content) {
        // AI 页的消息列表会占满剩余高度；若只给列表加padding，输入区仍会被底栏覆盖。
        // 必须缩进整个聊天根布局，让输入区与固定导航栏上下排列。
        View chatBottom = content.findViewById(R.id.chatBottomBar);
        View chatRoot = content.findViewById(R.id.chatRoot);
        if (chatBottom != null && chatRoot != null) {
            chatRoot.setPadding(chatRoot.getPaddingLeft(), chatRoot.getPaddingTop(),
                chatRoot.getPaddingRight(), chatRoot.getPaddingBottom()
                    + StyleKit.dp(activity, HEIGHT_DP));
            return;
        }
        View scroll = findScroll(content);
        int extra = StyleKit.dp(activity, HEIGHT_DP + 8);
        if (scroll != null) {
            scroll.setPadding(scroll.getPaddingLeft(), scroll.getPaddingTop(),
                scroll.getPaddingRight(), scroll.getPaddingBottom() + extra);
            if (scroll instanceof ViewGroup) {
                ((ViewGroup) scroll).setClipToPadding(true);
            }
            return;
        }
        if (content.getChildCount() > 0) {
            View child = content.getChildAt(0);
            child.setPadding(child.getPaddingLeft(), child.getPaddingTop(),
                child.getPaddingRight(), child.getPaddingBottom() + StyleKit.dp(activity, HEIGHT_DP));
        }
    }

    private static View findScroll(View root) {
        if (root instanceof NestedScrollView || root instanceof ScrollView) {
            return root;
        }
        if (root instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) root;
            for (int i = 0; i < group.getChildCount(); i++) {
                View found = findScroll(group.getChildAt(i));
                if (found != null) {
                    return found;
                }
            }
        }
        return null;
    }

    public static void refresh(Activity activity) {
        View bar = activity.findViewById(R.id.miuixNavRoot);
        if (bar == null) {
            return;
        }
        bar.setBackgroundColor(StyleKit.surface(activity));
    }
}
