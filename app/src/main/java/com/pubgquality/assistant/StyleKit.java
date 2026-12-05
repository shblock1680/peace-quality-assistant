package com.pubgquality.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;

import androidx.core.widget.NestedScrollView;

import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.ShapeAppearanceModel;

/**
 * KernelSU Style UIKit 0.1.2 的 Material / Miuix 布局参数。
 *
 * 来源为 APK 内 home_learn_more_url 指向的官方源码：
 * HomeMaterial / SettingsMaterial / SegmentedList / HomeMiuix / SettingsMiuix。
 * 液态玻璃不经过这里，继续使用原 Backdrop Catalog 组件。
 */
public final class StyleKit {

    // Material：Home/Settings 页边距和分组间距 16dp，列表最小行高 56dp，组间距 2dp。
    private static final int MATERIAL_PAGE = 16;
    private static final int MATERIAL_GAP = 16;
    private static final int MATERIAL_CARD_RADIUS = 16; // MaterialTheme.shapes.large
    private static final int MATERIAL_DIALOG_RADIUS = 28; // MaterialTheme.shapes.extraLarge

    // Miuix：Home/Settings 页边距和卡片间距 12dp，卡片内容统一 16dp。
    private static final int MIUIX_PAGE = 12;
    private static final int MIUIX_GAP = 12;
    private static final int MIUIX_CARD_RADIUS = 16;
    private static final int CONTENT_PADDING = 16;

    private StyleKit() {
    }

    public static void apply(Activity activity) {
        if (ThemeUtil.isGlassStyle(activity)) {
            return;
        }
        int surface = color(activity, "colorSurface", ThemeUtil.isNight(activity)
            ? 0xFF151515 : 0xFFFFFFFF);
        activity.getWindow().setBackgroundDrawable(new ColorDrawable(surface));
        activity.getWindow().setStatusBarColor(surface);
        activity.getWindow().setNavigationBarColor(surface);
        View root = activity.findViewById(android.R.id.content);
        if (root instanceof ViewGroup && ((ViewGroup) root).getChildCount() > 0) {
            View content = ((ViewGroup) root).getChildAt(0);
            content.setBackgroundColor(surface);
            applyTree(activity, content);
        }
    }

    public static void applyTree(Context context, View view) {
        if (ThemeUtil.isGlassStyle(context) || view == null) {
            return;
        }
        boolean miuix = ThemeUtil.isClassicStyle(context);
        int page = miuix ? MIUIX_PAGE : MATERIAL_PAGE;
        int gap = miuix ? MIUIX_GAP : MATERIAL_GAP;
        int radius = miuix ? MIUIX_CARD_RADIUS : MATERIAL_CARD_RADIUS;
        int surface = color(context, "colorSurface", miuix ? 0xFFFFFFFF : 0xFFF7F7FA);
        int outline = color(context, "colorOutlineVariant", 0x00000000);

        if (view instanceof GlassCard) {
            ((GlassCard) view).applyMaterialStyle(radius, surface, outline, 0);
            ViewGroup.LayoutParams raw = view.getLayoutParams();
            if (raw instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) raw).topMargin = dp(context, gap);
            }
        } else if (view instanceof Chip) {
            styleChip(context, (Chip) view);
        } else if (view instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) view;
            card.setRadius(dp(context, radius));
            card.setCardElevation(0);
            card.setStrokeWidth(0);
        } else if (view instanceof EditText) {
            styleInput(context, (EditText) view, radius);
        }

        if (view instanceof LinearLayout && view.getParent() instanceof GlassCard) {
            view.setPadding(dp(context, CONTENT_PADDING), dp(context, CONTENT_PADDING),
                dp(context, CONTENT_PADDING), dp(context, CONTENT_PADDING));
        }
        if (view instanceof LinearLayout
            && (view.getParent() instanceof NestedScrollView || view.getParent() instanceof ScrollView)) {
            view.setPadding(dp(context, page), view.getPaddingTop(),
                dp(context, page), view.getPaddingBottom());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyTree(context, group.getChildAt(i));
            }
        }
    }

    /** 非玻璃主页使用模板式上下分区，避免标题被四个导航按钮挤成多行。 */
    public static void applyMainNavigation(Activity activity) {
        if (ThemeUtil.isGlassStyle(activity)) {
            return;
        }
        LinearLayout column = activity.findViewById(R.id.btnColumn);
        if (column == null || !(column.getParent() instanceof LinearLayout)) {
            return;
        }
        LinearLayout header = (LinearLayout) column.getParent();
        if (header.getOrientation() == LinearLayout.VERTICAL) {
            return;
        }
        android.widget.TextView title = null;
        for (int i = 0; i < header.getChildCount(); i++) {
            View child = header.getChildAt(i);
            if (child instanceof android.widget.TextView) {
                title = (android.widget.TextView) child;
                break;
            }
        }
        if (title == null) {
            return;
        }

        View proxy = activity.findViewById(R.id.btnProxyTop);
        View settings = activity.findViewById(R.id.btnSettings);
        View browser = activity.findViewById(R.id.btnBrowser);
        header.removeView(title);
        header.removeView(column);
        if (proxy != null) {
            header.removeView(proxy);
        }
        if (settings != null) {
            header.removeView(settings);
        }
        header.setOrientation(LinearLayout.VERTICAL);
        header.addView(title, 0, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        LinearLayout navigation = new LinearLayout(activity);
        navigation.setOrientation(LinearLayout.HORIZONTAL);
        navigation.setGravity(android.view.Gravity.CENTER_VERTICAL);
        column.setOrientation(LinearLayout.HORIZONTAL);
        if (browser != null && browser.getLayoutParams() instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams params = (ViewGroup.MarginLayoutParams) browser.getLayoutParams();
            params.topMargin = 0;
            params.setMarginStart(dp(activity, 8));
        }
        navigation.addView(column);
        if (proxy != null) {
            navigation.addView(proxy);
        }
        if (settings != null) {
            navigation.addView(settings);
        }
        LinearLayout.LayoutParams navParams = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        navParams.topMargin = dp(activity, 12);
        header.addView(navigation, 1, navParams);
    }

    public static void styleChip(Context context, Chip chip) {
        if (ThemeUtil.isGlassStyle(context)) {
            return;
        }
        boolean miuix = ThemeUtil.isClassicStyle(context);
        float radius = dp(context, miuix ? MIUIX_CARD_RADIUS : MATERIAL_CARD_RADIUS);
        chip.setShapeAppearanceModel(ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, radius).build());
        chip.setMinHeight(dp(context, 40));
        chip.setChipStrokeWidth(0);
        chip.setEnsureMinTouchTargetSize(true);
        int surface = color(context, "colorSurfaceVariant", 0xFFE9EDF2);
        int selected = color(context, "colorPrimaryContainer", surface);
        int[][] states = {new int[]{android.R.attr.state_checked}, new int[]{}};
        chip.setChipBackgroundColor(new ColorStateList(states, new int[]{selected, surface}));
        int onSurface = color(context, "colorOnSurface", 0xFF111111);
        int onSelected = color(context, "colorOnPrimaryContainer", onSurface);
        chip.setTextColor(new ColorStateList(states, new int[]{onSelected, onSurface}));
    }

    private static void styleInput(Context context, EditText input, int radius) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(color(context, "colorSurfaceVariant", 0xFFE9EDF2));
        background.setCornerRadius(dp(context, radius));
        input.setBackground(background);
        input.setPadding(dp(context, 12), dp(context, 10), dp(context, 12), dp(context, 10));
    }

    public static int dialogBackground(Context context) {
        return color(context, "colorSurface", ThemeUtil.isNight(context)
            ? 0xFF1C1C1E : 0xFFF6F7FB);
    }

    public static float dialogCorner(Context context) {
        return dp(context, ThemeUtil.isClassicStyle(context)
            ? MIUIX_CARD_RADIUS : MATERIAL_DIALOG_RADIUS);
    }

    public static int dialogPadding(Context context) {
        // Miuix ConfirmDialog 按钮上间距 12dp；Material AlertDialog 内容内边距 24dp。
        return dp(context, ThemeUtil.isClassicStyle(context) ? 20 : 24);
    }

    public static int color(Context context, String name, int fallback) {
        int id = context.getResources().getIdentifier(name, "attr", context.getPackageName());
        TypedValue value = new TypedValue();
        if (id != 0 && context.getTheme().resolveAttribute(id, value, true)
            && value.type >= TypedValue.TYPE_FIRST_COLOR_INT
            && value.type <= TypedValue.TYPE_LAST_COLOR_INT) {
            return value.data;
        }
        return fallback;
    }

    public static int dp(Context context, float value) {
        return Math.round(value * context.getResources().getDisplayMetrics().density);
    }
}
