package com.pubgquality.assistant;

import android.app.Activity;
import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.materialswitch.MaterialSwitch;
import com.google.android.material.shape.CornerFamily;
import com.google.android.material.shape.ShapeAppearanceModel;
import com.google.android.material.slider.Slider;

/** KernelSU Style UIKit 的 Miuix 页面参数；液态玻璃不经过此主题。 */
public final class StyleKit {
    private static final int PAGE = 12;
    private static final int GAP = 12;
    private static final int CARD_RADIUS = 16;
    private static final int CONTENT_PADDING = 16;

    private StyleKit() {
    }

    public static int background(Context context) {
        return ThemeUtil.isNight(context) ? 0xFF000000 : 0xFFF7F7F7;
    }

    /** Miuix surface：顶栏和普通 NavigationBar。 */
    public static int surface(Context context) {
        return background(context);
    }

    /** Miuix surfaceContainer：Card 和弹窗。 */
    public static int card(Context context) {
        return ThemeUtil.isNight(context) ? 0xFF242424 : 0xFFFFFFFF;
    }

    /** Miuix secondaryVariant：普通 Button 和输入容器。 */
    public static int surfaceVariant(Context context) {
        return ThemeUtil.isNight(context) ? 0xFF434343 : 0xFFF0F0F0;
    }

    /** Miuix onSurfaceContainer / onBackground。 */
    public static int onSurface(Context context) {
        return ThemeUtil.isNight(context) ? 0xE6FFFFFF : 0xFF000000;
    }

    /** Miuix onSecondaryVariant：普通 Button 的文字。 */
    public static int controlText(Context context) {
        return ThemeUtil.isNight(context) ? 0xFFD9D9D9 : 0xFF303030;
    }

    /** Miuix onSurface：普通 NavigationBar 的图标和文字。 */
    public static int navText(Context context) {
        return ThemeUtil.isNight(context) ? 0xFFF2F2F2 : 0xFF000000;
    }

    public static int onSurfaceVariant(Context context) {
        return ThemeUtil.isNight(context) ? 0x80FFFFFF : 0x99000000;
    }

    public static int outline(Context context) {
        return ThemeUtil.isNight(context) ? 0xFF393939 : 0xFFE0E0E0;
    }

    public static int primary(Context context) {
        return color(context, "colorPrimary", 0xFF3482FF);
    }

    public static int onPrimary(Context context) {
        return color(context, "colorOnPrimary", 0xFFFFFFFF);
    }

    public static int danger(Context context) {
        return ThemeUtil.isNight(context) ? 0xFFFF6961 : 0xFFD93025;
    }

    public static void apply(Activity activity) {
        if (ThemeUtil.isGlassStyle(activity)) {
            return;
        }
        int background = background(activity);
        activity.getWindow().setBackgroundDrawable(new ColorDrawable(background));
        activity.getWindow().setStatusBarColor(background);
        activity.getWindow().setNavigationBarColor(surface(activity));
        View root = activity.findViewById(android.R.id.content);
        if (root instanceof ViewGroup && ((ViewGroup) root).getChildCount() > 0) {
            View content = ((ViewGroup) root).getChildAt(0);
            content.setBackgroundColor(background);
            if (activity instanceof SettingsActivity) {
                applyMiuixSettingsRows(activity);
            }
            applyTree(activity, content);
        }
        MiuixNav.refresh(activity);
    }

    public static void applyTree(Context context, View view) {
        if (ThemeUtil.isGlassStyle(context) || view == null
            || view.getId() == R.id.miuixNavRoot) {
            return;
        }
        if (view instanceof GlassCard) {
            ((GlassCard) view).applyMaterialStyle(CARD_RADIUS, card(context), Color.TRANSPARENT, 0);
            ViewGroup.LayoutParams raw = view.getLayoutParams();
            if (raw instanceof ViewGroup.MarginLayoutParams) {
                ((ViewGroup.MarginLayoutParams) raw).topMargin = dp(context, GAP);
            }
        } else if (view instanceof GlassButton) {
            styleButton(context, (GlassButton) view);
        } else if (view instanceof Chip) {
            styleChip(context, (Chip) view);
        } else if (view instanceof MaterialCardView) {
            MaterialCardView card = (MaterialCardView) view;
            card.setRadius(dp(context, CARD_RADIUS));
            card.setCardBackgroundColor(surfaceVariant(context));
            card.setCardElevation(0);
            card.setStrokeWidth(0);
        } else if (view instanceof EditText) {
            styleInput(context, (EditText) view);
        } else if (view instanceof MaterialSwitch) {
            MaterialSwitch control = (MaterialSwitch) view;
            control.setTextColor(onSurface(context));
            control.setMinHeight(dp(context, 48));
            int[][] states = {new int[]{android.R.attr.state_checked}, new int[]{}};
            control.setThumbTintList(new ColorStateList(states,
                new int[]{onPrimary(context), ThemeUtil.isNight(context) ? 0xFF98989F : 0xFFFFFFFF}));
            control.setTrackTintList(new ColorStateList(states,
                new int[]{primary(context), ThemeUtil.isNight(context) ? 0xFF48484A : 0xFFD1D1D6}));
        } else if (view instanceof Slider) {
            Slider slider = (Slider) view;
            slider.setThumbTintList(ColorStateList.valueOf(primary(context)));
            slider.setTrackActiveTintList(ColorStateList.valueOf(primary(context)));
            slider.setTrackInactiveTintList(ColorStateList.valueOf(outline(context)));
        } else if (view instanceof TextView) {
            styleText(context, (TextView) view);
        } else if (view instanceof MaterialButton) {
            ((MaterialButton) view).setCornerRadius(dp(context, 12));
            ((MaterialButton) view).setStrokeWidth(0);
        }

        if (view instanceof LinearLayout && view.getParent() instanceof GlassCard) {
            view.setPadding(dp(context, CONTENT_PADDING), dp(context, CONTENT_PADDING),
                dp(context, CONTENT_PADDING), dp(context, CONTENT_PADDING));
        }
        if (view instanceof LinearLayout
            && (view.getParent() instanceof NestedScrollView || view.getParent() instanceof ScrollView)) {
            view.setPadding(dp(context, PAGE), view.getPaddingTop(),
                dp(context, PAGE), view.getPaddingBottom());
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                applyTree(context, group.getChildAt(i));
            }
        }
    }

    private static void styleText(Context context, TextView text) {
        int current = text.getCurrentTextColor();
        int oldSecondary = color(context, "colorOnSurfaceVariant", 0xFF767680);
        int oldPrimary = color(context, "colorPrimary", primary(context));
        int oldDanger = context.getColor(R.color.danger);
        if (current == oldDanger || current == danger(context)) {
            text.setTextColor(danger(context));
        } else if (current == oldSecondary || current == onSurfaceVariant(context)) {
            text.setTextColor(onSurfaceVariant(context));
        } else if (current == oldPrimary || current == primary(context)) {
            text.setTextColor(primary(context));
        } else {
            text.setTextColor(onSurface(context));
        }
    }

    private static void styleButton(Context context, GlassButton button) {
        boolean primary = isPrimaryButton(button.getId());
        boolean danger = button.getId() == R.id.btnRemove
            || button.getId() == R.id.btnClearChats
            || button.getId() == R.id.btnClearWallpaper;
        int background = primary ? primary(context) : surfaceVariant(context);
        int foreground = primary ? onPrimary(context) : controlText(context);
        if (danger) {
            background = ThemeUtil.isNight(context) ? 0xFF2E0603 : 0xFFFDF6F4;
            foreground = danger(context);
        }
        button.applyMiuixStyle(background, foreground, 16f);
        button.setMinHeight(dp(context, 40));
        button.setInsetTop(0);
        button.setInsetBottom(0);
        button.setPadding(dp(context, 16), dp(context, 10), dp(context, 16), dp(context, 10));
        button.setStateListAnimator(null);
    }

    /** 弹窗采用 Miuix TextButton，而不是实心胶囊。 */
    public static void styleDialogButton(Context context, GlassButton button, boolean positive) {
        if (ThemeUtil.isGlassStyle(context)) {
            return;
        }
        button.applyMiuixStyle(Color.TRANSPARENT,
            positive ? primary(context) : onSurfaceVariant(context), 16f);
        button.setMinHeight(dp(context, 40));
        button.setInsetTop(0);
        button.setInsetBottom(0);
    }

    private static boolean isPrimaryButton(int id) {
        return id == R.id.btnApplyUnlock || id == R.id.btnSaveAi || id == R.id.btnDone
            || id == R.id.btnSend || id == R.id.btnSearch || id == R.id.btnFetchSub
            || id == R.id.btnVpnOn || id == R.id.btnLaunchGame || id == R.id.btnPermission;
    }

    public static void styleChip(Context context, Chip chip) {
        if (ThemeUtil.isGlassStyle(context)) {
            return;
        }
        chip.setShapeAppearanceModel(ShapeAppearanceModel.builder()
            .setAllCorners(CornerFamily.ROUNDED, dp(context, 10)).build());
        chip.setMinHeight(dp(context, 36));
        chip.setChipStrokeWidth(0);
        chip.setEnsureMinTouchTargetSize(true);
        int[][] states = {new int[]{android.R.attr.state_checked}, new int[]{}};
        if (chip.getParent() instanceof View
            && ((View) chip.getParent()).getId() == R.id.accentChips) {
            String key = String.valueOf(chip.getTag());
            for (int i = 0; i < ThemeUtil.ACCENT_KEYS.length; i++) {
                if (ThemeUtil.ACCENT_KEYS[i].equals(key)) {
                    chip.setChipBackgroundColor(ColorStateList.valueOf(
                        context.getColor(ThemeUtil.ACCENT_COLORS[i])));
                    chip.setTextColor(context.getColor(R.color.on_accent));
                    return;
                }
            }
        }
        int selectedBg = withAlpha(primary(context), ThemeUtil.isNight(context) ? 0x42 : 0x20);
        chip.setChipBackgroundColor(new ColorStateList(states,
            new int[]{selectedBg, surfaceVariant(context)}));
        chip.setTextColor(new ColorStateList(states,
            new int[]{primary(context), onSurface(context)}));
    }

    private static void styleInput(Context context, EditText input) {
        GradientDrawable background = new GradientDrawable();
        background.setColor(surfaceVariant(context));
        background.setCornerRadius(dp(context, 16));
        input.setBackground(background);
        input.setPadding(dp(context, 14), dp(context, 10), dp(context, 14), dp(context, 10));
        input.setTextColor(onSurface(context));
        input.setHintTextColor(onSurfaceVariant(context));
        input.setMinHeight(dp(context, 46));
    }

    private static void applyMiuixSettingsRows(Activity activity) {
        replaceWithRow(activity, R.id.btnChangeAuth, R.id.authModeStatus, false);
        replaceWithRow(activity, R.id.btnCheckUpdate, R.id.versionStatus, false);
        replaceWithRow(activity, R.id.btnOpenProxy, 0, false);
        replaceWithRow(activity, R.id.btnNotifyPermission, 0, false);
        replaceWithRow(activity, R.id.btnReplayTour, 0, false);
        replaceWithRow(activity, R.id.btnClearChats, 0, true);
    }

    private static void replaceWithRow(Activity activity, int buttonId, int summaryId, boolean danger) {
        View old = activity.findViewById(buttonId);
        if (old == null || !(old.getParent() instanceof ViewGroup) || old.getVisibility() == View.GONE) {
            return;
        }
        ViewGroup parent = (ViewGroup) old.getParent();
        if (parent.findViewWithTag("miuix_row_" + buttonId) != null) {
            return;
        }
        int index = parent.indexOfChild(old);
        CharSequence label = old instanceof MaterialButton ? ((MaterialButton) old).getText() : "打开";
        old.setVisibility(View.GONE);

        LinearLayout row = new LinearLayout(activity);
        row.setTag("miuix_row_" + buttonId);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setMinimumHeight(dp(activity, 58));
        row.setPadding(0, dp(activity, 8), 0, dp(activity, 8));
        TypedValue ripple = new TypedValue();
        if (activity.getTheme().resolveAttribute(android.R.attr.selectableItemBackground, ripple, true)) {
            row.setBackgroundResource(ripple.resourceId);
        }
        row.setClickable(true);
        row.setFocusable(true);
        row.setOnClickListener(v -> old.callOnClick());

        LinearLayout textColumn = new LinearLayout(activity);
        textColumn.setOrientation(LinearLayout.VERTICAL);
        TextView title = new TextView(activity);
        title.setText(label);
        title.setTextSize(16);
        title.setTextColor(danger ? danger(activity) : onSurface(activity));
        textColumn.addView(title);

        String summary = null;
        if (summaryId != 0) {
            TextView original = activity.findViewById(summaryId);
            if (original != null) {
                summary = original.getText().toString();
                original.setVisibility(View.GONE);
            }
        } else if (buttonId == R.id.btnOpenProxy) {
            summary = "订阅导入、节点选择与全局 VPN";
        } else if (buttonId == R.id.btnNotifyPermission) {
            summary = "显示下载和更新进度";
        } else if (buttonId == R.id.btnReplayTour) {
            summary = "重新查看主要功能";
        } else if (buttonId == R.id.btnClearChats) {
            summary = "删除全部会话和消息";
        }
        if (summary != null && !summary.isEmpty()) {
            TextView detail = new TextView(activity);
            detail.setText(summary);
            detail.setTextSize(12);
            detail.setTextColor(onSurfaceVariant(activity));
            LinearLayout.LayoutParams detailLp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            detailLp.topMargin = dp(activity, 3);
            textColumn.addView(detail, detailLp);
        }
        row.addView(textColumn, new LinearLayout.LayoutParams(0,
            ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView arrow = new TextView(activity);
        arrow.setText("›");
        arrow.setTextSize(26);
        arrow.setTextColor(onSurfaceVariant(activity));
        arrow.setGravity(Gravity.CENTER);
        row.addView(arrow, new LinearLayout.LayoutParams(dp(activity, 28), dp(activity, 48)));
        parent.addView(row, Math.min(index, parent.getChildCount()), new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
    }

    private static int withAlpha(int color, int alpha) {
        return (color & 0x00FFFFFF) | (alpha << 24);
    }

    public static int dialogBackground(Context context) {
        return surface(context);
    }

    public static float dialogCorner(Context context) {
        return dp(context, 20);
    }

    public static int dialogPadding(Context context) {
        return dp(context, 20);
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
