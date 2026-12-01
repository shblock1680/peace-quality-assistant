package com.pubgquality.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.Intent;
import android.net.VpnService;
import android.os.Build;
import android.os.ParcelFileDescriptor;

import androidx.core.app.NotificationCompat;

import java.io.File;

/** VpnService：建立 TUN 并把 fd 交给 mihomo。 */
public class MihomoVpnService extends VpnService {

    private static final String CHANNEL = "vpn";
    private static final int NOTIF_ID = 7301;
    public static final String ACTION_START = "start";
    public static final String ACTION_STOP = "stop";

    private ParcelFileDescriptor tun;
    private Thread starter;

    @Override
    public void onCreate() {
        super.onCreate();
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager manager = getSystemService(NotificationManager.class);
            if (manager != null) {
                manager.createNotificationChannel(new NotificationChannel(CHANNEL, "VPN 代理",
                    NotificationManager.IMPORTANCE_LOW));
            }
        }
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? ACTION_START : intent.getAction();
        if (ACTION_STOP.equals(action)) {
            stopTunnel();
            stopSelf();
            return START_NOT_STICKY;
        }
        startForeground(NOTIF_ID, buildNotification("正在启动 mihomo…"));
        if (tun != null) {
            return START_STICKY;
        }
        starter = new Thread(this::establishAndStart, "vpn-start");
        starter.start();
        return START_STICKY;
    }

    private void establishAndStart() {
        try {
            Builder builder = new Builder();
            builder.setSession("Peace 代理");
            builder.addAddress("172.19.0.1", 30);
            builder.addDnsServer("1.1.1.1");
            builder.addRoute("0.0.0.0", 0);
            builder.setMtu(1500);
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                builder.setMetered(false);
            }
            tun = builder.establish();
            if (tun == null) {
                updateNotification("VPN 建立失败（可能未授权）");
                stopSelf();
                return;
            }
            String raw = ThemeUtil.subRaw(this);
            if (raw == null || raw.trim().isEmpty()) {
                updateNotification("没有订阅配置，无法启动");
                stopSelf();
                return;
            }
            String node = ThemeUtil.activeNode(this);
            ProxyConfig.Node active = ProxyConfig.Node.parse(node);
            String nodeName = active == null ? "" : active.name;
            File config = MihomoCore.writeConfig(this, raw, nodeName, tun.getFd());
            boolean ok = MihomoCore.start(this, config);
            updateNotification(ok ? "mihomo 已启动" : "mihomo 启动失败");
            if (!ok) {
                stopTunnel();
                stopSelf();
            }
        } catch (Throwable t) {
            updateNotification("启动异常：" + t.getMessage());
            stopTunnel();
            stopSelf();
        }
    }

    private void stopTunnel() {
        MihomoCore.stop();
        if (tun != null) {
            try {
                tun.close();
            } catch (Throwable ignored) {
            }
            tun = null;
        }
        stopForeground(true);
    }

    private Notification buildNotification(String text) {
        Intent open = new Intent(this, SettingsActivity.class);
        PendingIntent pending = PendingIntent.getActivity(this, 0, open,
            PendingIntent.FLAG_UPDATE_CURRENT | PendingIntent.FLAG_IMMUTABLE);
        return new NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("Peace 代理")
            .setContentText(text)
            .setContentIntent(pending)
            .setOngoing(true)
            .build();
    }

    private void updateNotification(String text) {
        NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        if (manager != null) {
            manager.notify(NOTIF_ID, buildNotification(text));
        }
    }

    @Override
    public void onDestroy() {
        stopTunnel();
        super.onDestroy();
    }
}
