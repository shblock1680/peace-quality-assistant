package com.pubgquality.assistant;

import android.Manifest;
import android.app.Activity;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;

import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import androidx.core.content.ContextCompat;

/** 下载进度通知：申请通知权限 + 更新下载进度。 */
public final class DownloadNotifier {

    private static final String CHANNEL_ID = "downloads";
    private static final String CHANNEL_NAME = "下载进度";

    private DownloadNotifier() {
    }

    public static void ensureChannel(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            return;
        }
        NotificationManager manager = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(CHANNEL_ID, CHANNEL_NAME,
            NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("显示应用更新与文件下载进度");
        channel.setShowBadge(false);
        manager.createNotificationChannel(channel);
    }

    public static boolean hasPermission(Context context) {
        if (Build.VERSION.SDK_INT < 33) {
            return true;
        }
        return ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS)
            == PackageManager.PERMISSION_GRANTED;
    }

    /** Android 13+ 申请通知权限，结果不阻塞调用方。 */
    public static void requestPermission(Activity activity) {
        if (Build.VERSION.SDK_INT >= 33 && !hasPermission(activity)) {
            activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 9001);
        }
    }

    public static void progress(Context context, int id, String title, int percent) {
        if (!hasPermission(context)) {
            return;
        }
        ensureChannel(context);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle(title)
            .setContentText(percent + "%")
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setProgress(100, Math.max(0, Math.min(100, percent)), false);
        NotificationManagerCompat.from(context).notify(id, builder.build());
    }

    public static void completed(Context context, int id, String title, Uri apkUri) {
        if (!hasPermission(context)) {
            return;
        }
        ensureChannel(context);
        Intent install = new Intent(Intent.ACTION_VIEW);
        install.setDataAndType(apkUri, "application/vnd.android.package-archive");
        install.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_ACTIVITY_NEW_TASK);
        PendingIntent pending = PendingIntent.getActivity(context, id, install,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_download_done)
            .setContentTitle(title)
            .setContentText("下载完成，点击安装")
            .setContentIntent(pending)
            .setAutoCancel(true);
        NotificationManagerCompat.from(context).notify(id, builder.build());
    }

    public static void failed(Context context, int id, String title) {
        if (!hasPermission(context)) {
            return;
        }
        ensureChannel(context);
        NotificationCompat.Builder builder = new NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_notify_error)
            .setContentTitle(title)
            .setContentText("下载失败")
            .setAutoCancel(true);
        NotificationManagerCompat.from(context).notify(id, builder.build());
    }
}
