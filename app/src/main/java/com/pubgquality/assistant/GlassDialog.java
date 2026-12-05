package com.pubgquality.assistant;

import android.app.Dialog;
import android.content.Context;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.view.Gravity;
import android.view.ViewGroup;
import android.view.Window;
import android.view.WindowManager;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/** 液态玻璃风格的确认对话框（替换 MaterialAlertDialog 的简单确认场景）。 */
public final class GlassDialog {

    private GlassDialog() {
    }

    public static void confirm(Context context, String title, String message,
                               String positive, Runnable onPositive) {
        final Dialog dialog = new androidx.appcompat.app.AppCompatDialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int pad = StyleKit.dialogPadding(context);

        final android.widget.FrameLayout card = ThemeUtil.isGlassStyle(context)
            ? new android.widget.FrameLayout(context) : new GlassCard(context);
        android.graphics.drawable.GradientDrawable dialogBg = new android.graphics.drawable.GradientDrawable();
        dialogBg.setColor(StyleKit.dialogBackground(context));
        dialogBg.setCornerRadius(StyleKit.dialogCorner(context));
        if (!ThemeUtil.isGlassStyle(context)) {
            card.setBackground(dialogBg);
        }
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        card.addView(box);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(17);
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        titleView.setTextColor(color(context, "colorOnSurface", 0xFF1B1B1F));
        box.addView(titleView);

        if (message != null && !message.isEmpty()) {
            TextView messageView = new TextView(context);
            messageView.setText(message);
            messageView.setTextSize(13);
            messageView.setPadding(0, dp(context, 8), 0, 0);
            messageView.setTextColor(color(context, "colorOnSurfaceVariant", 0xFF5A6068));
            box.addView(messageView);
        }

        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.END);
        row.setPadding(0, dp(context, 16), 0, 0);

        GlassButton cancel = new GlassButton(context);
        cancel.setText("取消");
        cancel.setAllCaps(false);
        StyleKit.styleDialogButton(context, cancel, false);
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.setMarginEnd(dp(context, 10));
        row.addView(cancel, lp1);

        GlassButton ok = new GlassButton(context);
        ok.setText(positive);
        ok.setAllCaps(false);
        StyleKit.styleDialogButton(context, ok, true);
        ok.setOnClickListener(v -> {
            dialog.dismiss();
            onPositive.run();
        });
        row.addView(ok, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        box.addView(row);

        dialog.setContentView(card);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.45f;
            window.setAttributes(params);
        }
        dialog.show();
        if (ThemeUtil.isGlassStyle(context)) {
            RealGlassNav.attachDialog(card);
        }
        if (window != null) {
            window.setLayout(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.9f),
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    public static void confirm(Context context, String title, String message,
                               String positive, Runnable onPositive,
                               String negative, Runnable onNegative) {
        final Dialog dialog = new androidx.appcompat.app.AppCompatDialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int pad = StyleKit.dialogPadding(context);

        final android.widget.FrameLayout card = ThemeUtil.isGlassStyle(context)
            ? new android.widget.FrameLayout(context) : new GlassCard(context);
        android.graphics.drawable.GradientDrawable dialogBg = new android.graphics.drawable.GradientDrawable();
        dialogBg.setColor(StyleKit.dialogBackground(context));
        dialogBg.setCornerRadius(StyleKit.dialogCorner(context));
        if (!ThemeUtil.isGlassStyle(context)) {
            card.setBackground(dialogBg);
        }
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        card.addView(box);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(17);
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        titleView.setTextColor(color(context, "colorOnSurface", 0xFF1B1B1F));
        box.addView(titleView);

        if (message != null && !message.isEmpty()) {
            TextView messageView = new TextView(context);
            messageView.setText(message);
            messageView.setTextSize(13);
            messageView.setLineSpacing(dp(context, 3), 1f);
            messageView.setTextColor(color(context, "colorOnSurface", 0xFF1B1B1F));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.topMargin = dp(context, 10);
            box.addView(messageView, lp);
        }

        LinearLayout row = new LinearLayout(context);
        row.setGravity(android.view.Gravity.END);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(context, 16);
        box.addView(row, rowLp);

        GlassButton cancel = new GlassButton(context);
        cancel.setText(negative);
        cancel.setAllCaps(false);
        cancel.setOnClickListener(v -> {
            dialog.dismiss();
            if (onNegative != null) {
                onNegative.run();
            }
        });
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.setMarginEnd(dp(context, 10));
        row.addView(cancel, lp1);

        GlassButton ok = new GlassButton(context);
        ok.setText(positive);
        ok.setAllCaps(false);
        StyleKit.styleDialogButton(context, ok, true);
        ok.setOnClickListener(v -> {
            dialog.dismiss();
            if (onPositive != null) {
                onPositive.run();
            }
        });
        row.addView(ok, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(card);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.45f;
            window.setAttributes(params);
        }
        dialog.show();
        if (ThemeUtil.isGlassStyle(context)) {
            RealGlassNav.attachDialog(card);
        }
        if (window != null) {
            window.setLayout(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.9f),
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }


    public interface OnPick {
        void onPick(int index);
    }

    /** 液态玻璃列表弹窗：radio=true 显示单选圆点；neutral 可为空。 */
    public static void list(Context context, String title, CharSequence[] items, int checked,
                            boolean radio, String neutral, Runnable onNeutral, OnPick onPick) {
        final Dialog dialog = new androidx.appcompat.app.AppCompatDialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int pad = StyleKit.dialogPadding(context);

        final android.widget.FrameLayout card = ThemeUtil.isGlassStyle(context)
            ? new android.widget.FrameLayout(context) : new GlassCard(context);
        android.graphics.drawable.GradientDrawable dialogBg = new android.graphics.drawable.GradientDrawable();
        dialogBg.setColor(StyleKit.dialogBackground(context));
        dialogBg.setCornerRadius(StyleKit.dialogCorner(context));
        if (!ThemeUtil.isGlassStyle(context)) {
            card.setBackground(dialogBg);
        }
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        card.addView(box);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(17);
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        titleView.setTextColor(color(context, "colorOnSurface", 0xFF1B1B1F));
        box.addView(titleView);

        ScrollView scroll = new ScrollView(context);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f);
        scrollLp.topMargin = dp(context, 8);
        scrollLp.bottomMargin = dp(context, 8);
        LinearLayout list = new LinearLayout(context);
        list.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(list);
        box.addView(scroll, scrollLp);

        for (int i = 0; i < items.length; i++) {
            final int index = i;
            LinearLayout row = new LinearLayout(context);
            row.setOrientation(LinearLayout.HORIZONTAL);
            row.setGravity(android.view.Gravity.CENTER_VERTICAL);
            row.setPadding(dp(context, 4), dp(context, 10), dp(context, 4), dp(context, 10));
            row.setBackgroundColor(0x00000000);
            if (radio) {
                android.widget.RadioButton dot = new android.widget.RadioButton(context);
                dot.setChecked(i == checked);
                dot.setClickable(false);
                dot.setFocusable(false);
                row.addView(dot);
            }
            TextView label = new TextView(context);
            label.setText(items[i]);
            label.setTextSize(14);
            label.setTextColor(color(context, "colorOnSurface", 0xFF1B1B1F));
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            label.setLayoutParams(lp);
            row.addView(label);
            row.setOnClickListener(v -> {
                dialog.dismiss();
                if (onPick != null) {
                    onPick.onPick(index);
                }
            });
            list.addView(row);
        }

        LinearLayout actions = new LinearLayout(context);
        actions.setGravity(android.view.Gravity.END);
        LinearLayout.LayoutParams actionsLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        actionsLp.topMargin = dp(context, 8);
        box.addView(actions, actionsLp);

        if (neutral != null && onNeutral != null) {
            GlassButton extra = new GlassButton(context);
            extra.setText(neutral);
            extra.setAllCaps(false);
            extra.setOnClickListener(v -> {
                dialog.dismiss();
                onNeutral.run();
            });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            lp.setMarginEnd(dp(context, 10));
            actions.addView(extra, lp);
        }
        GlassButton cancel = new GlassButton(context);
        cancel.setText("取消");
        cancel.setAllCaps(false);
        StyleKit.styleDialogButton(context, cancel, false);
        cancel.setOnClickListener(v -> dialog.dismiss());
        actions.addView(cancel, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(card);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.45f;
            window.setAttributes(params);
        }
        dialog.show();
        if (ThemeUtil.isGlassStyle(context)) {
            RealGlassNav.attachDialog(card);
        }
        if (window != null) {
            window.setLayout(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.9f),
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    /** 玻璃输入框弹窗（多行文本编辑器）。 */
    public static void input(Context context, String title, String initial, String positive,
                             java.util.function.Consumer<String> onPositive) {
        final Dialog dialog = new androidx.appcompat.app.AppCompatDialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int pad = StyleKit.dialogPadding(context);

        final android.widget.FrameLayout card = ThemeUtil.isGlassStyle(context)
            ? new android.widget.FrameLayout(context) : new GlassCard(context);
        android.graphics.drawable.GradientDrawable dialogBg = new android.graphics.drawable.GradientDrawable();
        dialogBg.setColor(StyleKit.dialogBackground(context));
        dialogBg.setCornerRadius(StyleKit.dialogCorner(context));
        if (!ThemeUtil.isGlassStyle(context)) {
            card.setBackground(dialogBg);
        }
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(pad, pad, pad, pad);
        card.addView(box);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(17);
        titleView.setTypeface(null, android.graphics.Typeface.BOLD);
        titleView.setTextColor(color(context, "colorOnSurface", 0xFF1B1B1F));
        box.addView(titleView);

        android.widget.EditText editor = new android.widget.EditText(context);
        editor.setInputType(android.text.InputType.TYPE_CLASS_TEXT
            | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE
            | android.text.InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        editor.setTypeface(android.graphics.Typeface.MONOSPACE);
        editor.setTextSize(10);
        editor.setMinLines(12);
        editor.setText(initial);
        editor.setTextColor(color(context, "colorOnSurface", 0xFF1B1B1F));
        LinearLayout.LayoutParams editorLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        editorLp.topMargin = dp(context, 10);
        box.addView(editor, editorLp);

        LinearLayout row = new LinearLayout(context);
        row.setGravity(Gravity.END);
        LinearLayout.LayoutParams rowLp = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        rowLp.topMargin = dp(context, 14);
        box.addView(row, rowLp);

        GlassButton cancel = new GlassButton(context);
        cancel.setText("取消");
        cancel.setAllCaps(false);
        StyleKit.styleDialogButton(context, cancel, false);
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.setMarginEnd(dp(context, 10));
        row.addView(cancel, lp1);

        GlassButton ok = new GlassButton(context);
        ok.setText(positive);
        ok.setAllCaps(false);
        StyleKit.styleDialogButton(context, ok, true);
        ok.setOnClickListener(v -> {
            String text = editor.getText().toString();
            dialog.dismiss();
            if (onPositive != null) {
                onPositive.accept(text);
            }
        });
        row.addView(ok, new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        dialog.setContentView(card);
        Window window = dialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            window.setLayout(WindowManager.LayoutParams.MATCH_PARENT,
                WindowManager.LayoutParams.WRAP_CONTENT);
            window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0.45f;
            window.setAttributes(params);
        }
        dialog.show();
        if (ThemeUtil.isGlassStyle(context)) {
            RealGlassNav.attachDialog(card);
        }
        if (window != null) {
            window.setLayout(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.9f),
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }
    private static int dp(Context context, float v) {
        return Math.round(v * context.getResources().getDisplayMetrics().density);
    }

    private static int color(Context context, String name, int fallback) {
        int id = context.getResources().getIdentifier(name, "attr", context.getPackageName());
        if (id != 0) {
            android.util.TypedValue value = new android.util.TypedValue();
            if (context.getTheme().resolveAttribute(id, value, true)
                && value.type >= android.util.TypedValue.TYPE_FIRST_COLOR_INT
                && value.type <= android.util.TypedValue.TYPE_LAST_COLOR_INT) {
                return value.data;
            }
        }
        return fallback;
    }
}
