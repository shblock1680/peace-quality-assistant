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
import android.widget.TextView;

/** 液态玻璃风格的确认对话框（替换 MaterialAlertDialog 的简单确认场景）。 */
public final class GlassDialog {

    private GlassDialog() {
    }

    public static void confirm(Context context, String title, String message,
                               String positive, Runnable onPositive) {
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int pad = dp(context, 20);

        GlassCard card = new GlassCard(context);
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
        cancel.setOnClickListener(v -> dialog.dismiss());
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp1.setMarginEnd(dp(context, 10));
        row.addView(cancel, lp1);

        GlassButton ok = new GlassButton(context);
        ok.setText(positive);
        ok.setAllCaps(false);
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
        if (window != null) {
            window.setLayout(Math.round(context.getResources().getDisplayMetrics().widthPixels * 0.9f),
                WindowManager.LayoutParams.WRAP_CONTENT);
        }
    }

    public static void confirm(Context context, String title, String message,
                               String positive, Runnable onPositive,
                               String negative, Runnable onNegative) {
        final Dialog dialog = new Dialog(context);
        dialog.requestWindowFeature(Window.FEATURE_NO_TITLE);
        int pad = dp(context, 20);

        GlassCard card = new GlassCard(context);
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
