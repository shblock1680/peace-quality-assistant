package com.pubgquality.assistant;

import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;
import androidx.core.content.FileProvider;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.List;
import java.util.Map;

/** 下载管理：查看进度/速度，暂停、继续、取消。 */
public class DownloadsActivity extends AppCompatActivity {

    private LinearLayout taskList;
    private TextView downloadDir;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Map<String, Long> lastBytes = new HashMap<>();
    private final Map<String, Long> lastTime = new HashMap<>();
    private final Map<String, Long> speeds = new HashMap<>();
    private final Map<String, TextView> rowViews = new HashMap<>();
    private final Map<String, ProgressBar> barViews = new HashMap<>();
    private String lastSignature = "";

    private final Runnable ticker = new Runnable() {
        @Override
        public void run() {
            render();
            handler.postDelayed(this, 700);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_downloads);

        GlassNav.attach(this, GlassNav.TAB_BROWSER);
        SwipePager.install(this, GlassNav.TAB_BROWSER);
        taskList = findViewById(R.id.taskList);
        downloadDir = findViewById(R.id.downloadDir);
        TaskRepo.init(this);
        downloadDir.setText("保存位置：手机「下载」目录（Download）");

        findViewById(R.id.btnClearDone).setOnClickListener(v -> {
            for (TaskRepo.Task task : TaskRepo.all()) {
                if (TaskRepo.STATE_DONE.equals(task.state)
                    || TaskRepo.STATE_CANCELED.equals(task.state)
                    || TaskRepo.STATE_FAILED.equals(task.state)) {
                    TaskRepo.remove(task.id);
                }
            }
            render();
        });

        render();
    }

    @Override
    protected void onResume() {
        super.onResume();
        handler.removeCallbacks(ticker);
        handler.post(ticker);
    }

    @Override
    protected void onPause() {
        super.onPause();
        handler.removeCallbacks(ticker);
    }

    private void render() {
        List<TaskRepo.Task> tasks = TaskRepo.all();
        StringBuilder signature = new StringBuilder();
        for (TaskRepo.Task task : tasks) {
            signature.append(task.id).append(':').append(task.state).append(';');
        }
        // 只在任务集合或状态变化时重建，避免每 700ms 把按钮换掉导致点击落空。
        if (!signature.toString().equals(lastSignature)) {
            lastSignature = signature.toString();
            rebuild(tasks);
            return;
        }
        long now = System.currentTimeMillis();
        for (TaskRepo.Task task : tasks) {
            updateInfo(task, now);
            ProgressBar bar = barViews.get(task.id);
            if (bar != null && task.total > 0) {
                bar.setIndeterminate(false);
                bar.setProgress((int) (1000L * task.downloaded() / task.total));
            }
        }
    }

    private void rebuild(List<TaskRepo.Task> tasks) {
        taskList.removeAllViews();
        rowViews.clear();
        barViews.clear();
        if (tasks.isEmpty()) {
            TextView empty = new TextView(this);
            empty.setText("还没有下载任务。在浏览器里点下载链接就会出现在这里。");
            empty.setTextAppearance(R.style.MetaText);
            empty.setPadding(dp(8), dp(16), dp(8), dp(8));
            taskList.addView(empty);
            return;
        }
        long now = System.currentTimeMillis();
        for (TaskRepo.Task task : tasks) {
            taskList.addView(buildRow(task, now));
        }
    }

    private View buildRow(TaskRepo.Task task, long now) {
        MaterialCardView card = new MaterialCardView(this);
        card.setCardBackgroundColor(themeColor("colorSurface", 0xFF151B23));
        card.setRadius(dp(16));
        card.setCardElevation(0);

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        int pad = dp(14);
        box.setPadding(pad, pad, pad, pad);

        TextView name = new TextView(this);
        name.setText(task.name);
        name.setTextColor(themeColor("colorOnSurface", 0xFFE9EDF1));
        name.setTextSize(14);
        name.setMaxLines(2);
        box.addView(name);

        TextView info = new TextView(this);
        info.setTextColor(themeColor("colorOnSurfaceVariant", 0xFF98A2AE));
        info.setTextSize(11);
        info.setPadding(0, dp(4), 0, dp(6));
        box.addView(info);
        rowViews.put(task.id, info);

        ProgressBar bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setMax(1000);
        barViews.put(task.id, bar);
        if (task.total > 0) {
            bar.setProgress((int) (1000L * task.downloaded() / task.total));
        } else {
            bar.setIndeterminate(TaskRepo.STATE_RUNNING.equals(task.state));
        }
        box.addView(bar, new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(6)));

        LinearLayout buttons = new LinearLayout(this);
        buttons.setOrientation(LinearLayout.HORIZONTAL);
        buttons.setPadding(0, dp(8), 0, 0);

        if (TaskRepo.STATE_RUNNING.equals(task.state)) {
            buttons.addView(button("暂停", v -> {
                TaskService.start(this, TaskService.ACTION_PAUSE, task.id);
            }));
        } else if (TaskRepo.STATE_PAUSED.equals(task.state)
            || TaskRepo.STATE_FAILED.equals(task.state)) {
            buttons.addView(button("继续", v -> {
                TaskService.start(this, TaskService.ACTION_RESUME, task.id);
            }));
        }
        if (!TaskRepo.STATE_DONE.equals(task.state)
            && !TaskRepo.STATE_CANCELED.equals(task.state)) {
            buttons.addView(button("取消", v -> {
                TaskService.start(this, TaskService.ACTION_CANCEL, task.id);
            }));
        }
        if (TaskRepo.STATE_DONE.equals(task.state)) {
            buttons.addView(button("打开", v -> openFile(task)));
            card.setOnClickListener(v -> openFile(task));
            buttons.addView(button("删除记录", v -> {
                TaskRepo.remove(task.id);
                render();
            }));
        }
        box.addView(buttons);

        card.addView(box);

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.bottomMargin = dp(8);
        card.setLayoutParams(params);

        updateInfo(task, now);
        return card;
    }

    private void updateInfo(TaskRepo.Task task, long now) {
        TextView view = rowViews.get(task.id);
        if (view == null) {
            return;
        }
        Long prev = lastBytes.get(task.id);
        Long prevTime = lastTime.get(task.id);
        long done = task.downloaded();
        if (prev != null && prevTime != null && now > prevTime && done >= prev) {
            speeds.put(task.id, (done - prev) * 1000L / (now - prevTime));
        }
        lastBytes.put(task.id, done);
        lastTime.put(task.id, now);

        String stateText;
        switch (task.state) {
            case TaskRepo.STATE_RUNNING:
                stateText = "下载中";
                break;
            case TaskRepo.STATE_PAUSED:
                stateText = "已暂停";
                break;
            case TaskRepo.STATE_DONE:
                stateText = "已完成";
                break;
            case TaskRepo.STATE_CANCELED:
                stateText = "已取消";
                break;
            default:
                stateText = "失败";
                break;
        }
        StringBuilder sb = new StringBuilder();
        sb.append(stateText).append(" · ")
            .append(formatSize(done));
        if (task.total > 0) {
            sb.append(" / ").append(formatSize(task.total));
        }
        Long speed = speeds.get(task.id);
        if (speed != null && speed > 0 && TaskRepo.STATE_RUNNING.equals(task.state)) {
            sb.append(" · ").append(formatSize(speed)).append("/s");
        }
        if (!task.error.isEmpty()) {
            sb.append(" · ").append(task.error);
        }
        view.setText(sb.toString());
    }

    /** 列出所有能打开该文件的应用，弹窗让用户选一个。 */
    private void openFile(TaskRepo.Task task) {
        java.io.File file = TaskRepo.finalFile(this, task);
        boolean viaMedia = task.uri != null && !task.uri.isEmpty();
        if (!viaMedia && !file.exists()) {
            toast("文件不存在（可能已被删除）");
            return;
        }
        String mime = mimeOf(file.getName());
        Uri uri = null;
        Intent view = new Intent(Intent.ACTION_VIEW);
        if (task.uri != null && !task.uri.isEmpty()) {
            uri = Uri.parse(task.uri);
        } else {
            try {
                uri = FileProvider.getUriForFile(this, getPackageName() + ".files", file);
            } catch (Throwable t) {
                toast("无法共享文件：" + t.getMessage());
                return;
            }
        }
        view.setDataAndType(uri, mime);
        view.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);

        List<ResolveInfo> resolved = getPackageManager().queryIntentActivities(view, 0);
        LinkedHashMap<String, ResolveInfo> byPackage = new LinkedHashMap<>();
        for (ResolveInfo info : resolved) {
            if (info.activityInfo == null) {
                continue;
            }
            String pkg = info.activityInfo.packageName;
            if (!byPackage.containsKey(pkg) && !pkg.equals(getPackageName())) {
                byPackage.put(pkg, info);
            }
        }
        if (byPackage.isEmpty()) {
            toast("没有能打开这个文件的应用（" + mime + "）");
            return;
        }
        List<ResolveInfo> handlers = new ArrayList<>(byPackage.values());
        String[] labels = new String[handlers.size()];
        for (int i = 0; i < handlers.size(); i++) {
            labels[i] = handlers.get(i).loadLabel(getPackageManager()).toString();
        }
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("选择打开方式")
            .setItems(labels, (dialog, which) -> launchWith(handlers.get(which), view))
            .setNegativeButton("取消", null)
            .show();
    }

    private void launchWith(ResolveInfo info, Intent base) {
        Intent intent = new Intent(base);
        intent.setComponent(new ComponentName(info.activityInfo.packageName, info.activityInfo.name));
        // 显式授权给目标应用，部分系统安装器只认显式 grant
        if (base.getData() != null) {
            try {
                grantUriPermission(info.activityInfo.packageName, base.getData(),
                    Intent.FLAG_GRANT_READ_URI_PERMISSION);
            } catch (Throwable ignored) {
            }
        }
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
            | Intent.FLAG_ACTIVITY_NEW_TASK);
        try {
            startActivity(intent);
        } catch (Throwable t) {
            toast("打开失败：" + t.getMessage());
        }
    }
    private static String mimeOf(String name) {
        int dot = name.lastIndexOf('.');
        if (dot > 0 && dot < name.length() - 1) {
            String ext = name.substring(dot + 1).toLowerCase(java.util.Locale.ROOT);
            String mime = android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
            if (mime != null) {
                return mime;
            }
        }
        return "*/*";
    }

    private void toast(String message) {
        android.widget.Toast.makeText(this, message, android.widget.Toast.LENGTH_SHORT).show();
    }
    private MaterialButton button(String text, View.OnClickListener listener) {
        MaterialButton button = new MaterialButton(this);
        button.setText(text);
        button.setTextSize(12);
        button.setAllCaps(false);
        button.setMinWidth(0);
        button.setMinimumWidth(0);
        button.setPadding(dp(14), dp(4), dp(14), dp(4));
        button.setTextColor(themeColor("colorOnSurface", 0xFFE9EDF1));
        button.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
            themeColor("colorSurfaceVariant", 0xFF1E2630)));
        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.rightMargin = dp(8);
        button.setLayoutParams(params);
        button.setOnClickListener(listener);
        return button;
    }

    private static String formatSize(long bytes) {
        if (bytes < 1024) {
            return bytes + " B";
        }
        if (bytes < 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0);
        }
        if (bytes < 1024L * 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024.0);
        }
        return String.format(java.util.Locale.US, "%.2f GB", bytes / 1024.0 / 1024.0 / 1024.0);
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private int themeColor(String name, int fallback) {
        int id = getResources().getIdentifier(name, "attr", getPackageName());
        if (id != 0) {
            android.util.TypedValue value = new android.util.TypedValue();
            if (getTheme().resolveAttribute(id, value, true)) {
                return value.data;
            }
        }
        return fallback;
    }
}
