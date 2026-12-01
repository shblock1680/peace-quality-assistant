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
        Context app = context.getApplicationContext();
        new Thread(() -> {
            try {
                HttpURLConnection conn = (HttpURLConnection) new URL(API).openConnection();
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
                if (tag.equals(ThemeUtil.lastSeenTag(app))) {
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

    private static String trim(String text, int max) {
        if (text == null) {
            return "";
        }
        return text.length() <= max ? text : text.substring(0, max) + "\n…";
    }

    private static void download(Context context, String tag, String url) {
        try {
            DownloadManager.Request request = new DownloadManager.Request(Uri.parse(url));
            request.setTitle("Peace画质助手 " + tag);
            request.setDescription("正在下载新版本…");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,
                "PeaceAssistant-" + tag + ".apk");
            DownloadManager manager = (DownloadManager) context.getSystemService(Context.DOWNLOAD_SERVICE);
            if (manager != null) {
                manager.enqueue(request);
                android.widget.Toast.makeText(context, "已开始下载，完成后在通知栏点击安装", android.widget.Toast.LENGTH_LONG).show();
            }
        } catch (Throwable t) {
            android.widget.Toast.makeText(context, "下载失败：" + t.getMessage(), android.widget.Toast.LENGTH_LONG).show();
        }
    }
}
