package com.pubgquality.assistant;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

/** 启动时检查 GitHub Releases 是否有新版本。 */
public final class UpdateChecker {

    private static final String API =
        "https://api.github.com/repos/shblock1680/peace-quality-assistant/releases/latest";

    private UpdateChecker() {
    }

    public static void check(Context context) {
        check(context, false);
    }

    /** manual=true 时忽略"已提示过"，始终给用户反馈。 */
    public static void check(Context context, boolean manual) {
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) ProxyUtil.open(new URL(API));
                conn.setConnectTimeout(8000);
                conn.setReadTimeout(8000);
                conn.setRequestProperty("Accept", "application/vnd.github+json");
                conn.setRequestProperty("User-Agent", "PeaceAssistant-UpdateChecker");
                if (conn.getResponseCode() != 200) {
                    return;
                }
                StringBuilder sb = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                }
                conn.disconnect();

                JSONObject json = new JSONObject(sb.toString());
                String tag = json.optString("tag_name", "");
                String body = json.optString("body", "");
                String apkUrl = null;
                JSONArray assets = json.optJSONArray("assets");
                if (assets != null) {
                    for (int i = 0; i < assets.length(); i++) {
                        JSONObject asset = assets.getJSONObject(i);
                        String name = asset.optString("name", "");
                        if (name.endsWith(".apk")) {
                            apkUrl = asset.optString("browser_download_url", null);
                            break;
                        }
                    }
                }
                if (tag.isEmpty() || apkUrl == null) {
                    return;
                }
                String current = app.getPackageManager().getPackageInfo(app.getPackageName(), 0).versionName;
                boolean newer = compareVersions(tag, current) > 0;
                if (!manual && (!newer || tag.equals(ThemeUtil.lastSeenTag(app)))) {
                    return;
                }
                if (manual && !newer) {
                    final String cur = current;
                    new Handler(Looper.getMainLooper()).post(() -> android.widget.Toast.makeText(app,
                        "已是最新版本：" + cur, android.widget.Toast.LENGTH_SHORT).show());
                    return;
                }
                final String finalTag = tag;
                final String finalBody = body;
                final String finalUrl = apkUrl;
                new Handler(Looper.getMainLooper()).post(() ->
                    showDialog(app, finalTag, finalBody, finalUrl));
            } catch (Throwable ignored) {
            }
        }, "update-check").start();
    }

    private static void showDialog(Context context, String tag, String body, String apkUrl) {
        if (!(context instanceof android.app.Activity) && !(context instanceof MainActivity)) {
            // 需要 Activity 才能弹窗
        }
        String message = "发现新版本：" + tag + "\n\n" + trim(body, 1200);
        android.app.Activity activity = currentActivity;
        if (activity == null) {
            return;
        }
        GlassDialog.confirm(activity, "发现新版本 " + tag, message, "立即更新", () -> {
            download(activity, tag, apkUrl);
            ThemeUtil.setLastSeenTag(activity, tag);
        }, "暂不更新", () -> ThemeUtil.setLastSeenTag(activity, tag));
    }

    private static volatile android.app.Activity currentActivity;

    public static void setCurrentActivity(android.app.Activity activity) {
        currentActivity = activity;
    }

    /** 比较 "v1.2.3" 与 "1.2.3"，返回 >0 表示 remote 更新。 */
    private static int compareVersions(String remoteTag, String localVersion) {
        int[] a = parseVersion(remoteTag);
        int[] b = parseVersion(localVersion);
        for (int i = 0; i < Math.max(a.length, b.length); i++) {
            int x = i < a.length ? a[i] : 0;
            int y = i < b.length ? b[i] : 0;
            if (x != y) {
                return x - y;
            }
        }
        return 0;
    }

    private static int[] parseVersion(String text) {
        if (text == null) {
            return new int[0];
        }
        String cleaned = text.trim().replaceFirst("^[vV]", "");
        String[] parts = cleaned.split("[^0-9]+");
        int[] result = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                result[i] = Integer.parseInt(parts[i]);
            } catch (Throwable ignored) {
                result[i] = 0;
            }
        }
        return result;
    }

    private static String trim(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "\n…";
    }

    private static void watch(DownloadManager manager, long id, Context context, String title, String fileName) {
        int lastPercent = -1;
        while (true) {
            try {
                DownloadManager.Query query = new DownloadManager.Query().setFilterById(id);
                try (android.database.Cursor cursor = manager.query(query)) {
                    if (cursor == null || !cursor.moveToFirst()) {
                        return;
                    }
                    int status = cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS));
                    long done = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR));
                    long total = cursor.getLong(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES));
                    if (status == DownloadManager.STATUS_SUCCESSFUL) {
                        java.io.File file = new java.io.File(
                            context.getExternalFilesDir(Environment.DIRECTORY_DOWNLOADS), fileName);
                        android.net.Uri uri = androidx.core.content.FileProvider.getUriForFile(context,
                            context.getPackageName() + ".files", file);
                        DownloadNotifier.completed(context, 4201, title, uri);
                        return;
                    }
                    if (status == DownloadManager.STATUS_FAILED) {
                        DownloadNotifier.failed(context, 4201, title);
                        return;
                    }
                    int percent = total > 0 ? (int) (done * 100 / total) : 0;
                    if (percent != lastPercent) {
                        DownloadNotifier.progress(context, 4201, title, percent);
                        lastPercent = percent;
                    }
                }
                Thread.sleep(500);
            } catch (Throwable t) {
                return;
            }
        }
    }

    private static void download(Context context, String tag, String url) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle("Peace画质助手 " + tag);
            request.setDescription("正在下载新版本…");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE);
            String fileName = "PeaceAssistant-" + tag + ".apk";
            request.setDestinationInExternalFilesDir(context, Environment.DIRECTORY_DOWNLOADS, fileName);
            DownloadManager manager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager != null) {
                final long downloadId = manager.enqueue(request);
                DownloadNotifier.ensureChannel(context);
                if (!DownloadNotifier.hasPermission(context)) {
                    android.widget.Toast.makeText(context, "未授予通知权限，无法显示下载进度", android.widget.Toast.LENGTH_LONG).show();
                } else {
                    android.widget.Toast.makeText(context, "已开始下载，可在通知栏查看进度", android.widget.Toast.LENGTH_LONG).show();
                }
                final String title = "Peace画质助手 " + tag;
                new Thread(() -> watch(manager, downloadId, context, title, fileName), "download-watch").start();
            }
        } catch (Throwable t) {
            android.widget.Toast.makeText(context, "下载失败：" + t.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
