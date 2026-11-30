package com.pubgquality.assistant;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Environment;
import android.os.IBinder;
import android.provider.MediaStore;

import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.RandomAccessFile;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 下载服务：多连接分片并行，支持暂停 / 继续 / 取消。 */
public class TaskService extends Service {

    public static final String ACTION_START = "task.start";
    public static final String ACTION_PAUSE = "task.pause";
    public static final String ACTION_RESUME = "task.resume";
    public static final String ACTION_CANCEL = "task.cancel";
    public static final String EXTRA_ID = "id";

    private static final String CHANNEL_ID = "downloads";
    private static final int NOTIFICATION_ID = 4101;
    private static final int BUFFER = 256 * 1024;
    /** 小于这个大小的文件没必要分片。 */
    private static final long SEGMENT_THRESHOLD = 1L * 1024 * 1024;
    /** 并行连接数。 */
    private static final int SEGMENTS = 6;

    private static final String UA =
        "Mozilla/5.0 (Linux; Android 12; ABR-AL90) AppleWebKit/537.36 "
            + "(KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36";

    private final ExecutorService pool = Executors.newCachedThreadPool();
    private final Map<String, Boolean> running = new ConcurrentHashMap<>();

    public static void start(Context context, String action, String id) {
        Intent intent = new Intent(context, TaskService.class)
            .setAction(action)
            .putExtra(EXTRA_ID, id);
        if (android.os.Build.VERSION.SDK_INT >= 26) {
            context.startForegroundService(intent);
        } else {
            context.startService(intent);
        }
    }

    @Override
    public void onCreate() {
        super.onCreate();
        TaskRepo.init(this);
        createChannel();
        startForeground(NOTIFICATION_ID, buildNotification());
    }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        String action = intent == null ? null : intent.getAction();
        String id = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        if (action != null && id != null) {
            TaskRepo.Task task = TaskRepo.get(id);
            if (task != null) {
                switch (action) {
                    case ACTION_START:
                    case ACTION_RESUME:
                        task.state = TaskRepo.STATE_RUNNING;
                        task.error = "";
                        TaskRepo.save();
                        launch(task);
                        break;
                    case ACTION_PAUSE:
                        if (TaskRepo.STATE_RUNNING.equals(task.state)) {
                            task.state = TaskRepo.STATE_PAUSED;
                            TaskRepo.save();
                        }
                        break;
                    case ACTION_CANCEL:
                        task.state = TaskRepo.STATE_CANCELED;
                        TaskRepo.save();
                        removeFiles(task);
                        break;
                    default:
                        break;
                }
            }
        }
        updateNotification();
        return START_STICKY;
    }

    private void launch(TaskRepo.Task task) {
        if (running.putIfAbsent(task.id, Boolean.TRUE) != null) {
            return;
        }
        pool.execute(() -> {
            try {
                download(task);
            } catch (Throwable t) {
                task.state = TaskRepo.STATE_FAILED;
                task.error = t.getMessage() == null ? String.valueOf(t) : t.getMessage();
            } finally {
                running.remove(task.id);
                TaskRepo.save();
                updateNotification();
            }
        });
    }

    private void download(TaskRepo.Task task) throws Exception {
        long startedAt = System.currentTimeMillis();
        if (task.total <= 0) {
            probe(task);
        }
        if (task.segDone.length != task.segCount) {
            task.segDone = new long[task.segCount];
        }
        File part = TaskRepo.partFile(this, task);
        if (!part.exists() && task.total > 0) {
            try (RandomAccessFile raf = new RandomAccessFile(part, "rw")) {
                raf.setLength(task.total);
            }
        }

        int count = Math.max(1, task.segCount);
        long total = task.total;
        long base = total > 0 ? total / count : -1;
        long remainder = total > 0 ? total % count : 0;

        List<Thread> threads = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            long start;
            long length;
            if (total > 0) {
                start = i * base + Math.min(i, remainder);
                length = base + (i < remainder ? 1 : 0);
            } else {
                start = 0;
                length = -1;
            }
            final int index = i;
            final long segStart = start;
            final long segLength = length;
            Thread thread = new Thread(() -> downloadSegment(task, index, segStart, segLength));
            thread.setDaemon(true);
            thread.start();
            threads.add(thread);
        }

        long lastSave = 0;
        boolean alive = true;
        while (alive) {
            alive = false;
            for (Thread thread : threads) {
                if (thread.isAlive()) {
                    alive = true;
                    break;
                }
            }
            long now = System.currentTimeMillis();
            if (now - lastSave > 1200) {
                lastSave = now;
                TaskRepo.save();
                updateNotification();
            }
            if (alive) {
                Thread.sleep(150);
            }
        }

        if (TaskRepo.STATE_CANCELED.equals(task.state)) {
            removeFiles(task);
            return;
        }
        if (TaskRepo.STATE_PAUSED.equals(task.state)) {
            TaskRepo.save();
            return;
        }
        long downloaded = task.downloaded();
        if (task.total > 0 && downloaded < task.total) {
            task.state = TaskRepo.STATE_FAILED;
            task.error = "未下载完整：" + downloaded + "/" + task.total;
            return;
        }
        File target = TaskRepo.finalFile(this, task);
        //noinspection ResultOfMethodCallIgnored
        target.delete();
        if (!part.renameTo(target)) {
            task.state = TaskRepo.STATE_FAILED;
            task.error = "重命名失败";
            return;
        }
        task.done = task.total > 0 ? task.total : downloaded;
        // 发布到手机公共「下载」目录；失败就留在应用私有目录，仍可打开
        boolean published = publishToDownloads(task, target);
        if (published) {
            //noinspection ResultOfMethodCallIgnored
            target.delete();
        }
        task.state = TaskRepo.STATE_DONE;
        android.util.Log.i("DSH", "done " + task.name + " bytes=" + task.done + " published=" + published);
    }

    /** 探测文件大小与是否支持 Range，决定分片数。 */
    private void probe(TaskRepo.Task task) throws Exception {
        HttpURLConnection conn = open(task.url, 0L);
        long total = -1;
        boolean ranges = false;
        try {
            conn.setRequestProperty("Range", "bytes=0-0");
            int code = conn.getResponseCode();
            if (code == 206) {
                total = parseTotal(conn.getHeaderField("Content-Range"));
                ranges = total > 0;
            } else if (code == 200) {
                total = conn.getContentLengthLong();
            } else {
                throw new IllegalStateException("HTTP " + code);
            }
        } finally {
            conn.disconnect();
        }
        task.total = total;
        task.segCount = ranges && total >= SEGMENT_THRESHOLD ? SEGMENTS : 1;
        task.segDone = new long[task.segCount];
        TaskRepo.save();
    }

    private static long parseTotal(String contentRange) {
        // bytes 0-0/12345
        if (contentRange == null) {
            return -1;
        }
        int slash = contentRange.lastIndexOf('/');
        if (slash < 0) {
            return -1;
        }
        try {
            return Long.parseLong(contentRange.substring(slash + 1).trim());
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private void downloadSegment(TaskRepo.Task task, int index, long segStart, long segLength) {
        int attempts = 0;
        while (attempts < 8) {
            if (!TaskRepo.STATE_RUNNING.equals(task.state)) {
                return;
            }
            long done = task.segDone[index];
            if (segLength >= 0 && done >= segLength) {
                return;
            }
            long before = done;
            boolean ended = trySegment(task, index, segStart, segLength);
            long after = task.segDone[index];
            if (segLength < 0 && ended) {
                return;
            }
            if (segLength >= 0 && after >= segLength) {
                return;
            }
            if (after > before) {
                // 有进展就重置重试次数，尽量把尾巴补齐
                attempts = 0;
            } else {
                attempts++;
                if (attempts >= 3) {
                    task.error = "分片 " + index + " 多次无进展";
                    return;
                }
            }
            if (!TaskRepo.STATE_RUNNING.equals(task.state)) {
                return;
            }
        }
    }

    /** 一次连接尝试；返回 true 表示读到流结束。 */
    private boolean trySegment(TaskRepo.Task task, int index, long segStart, long segLength) {
        File part = TaskRepo.partFile(this, task);
        long from = segStart + task.segDone[index];
        long end = segLength > 0 ? segStart + segLength - 1 : -1;
        if (end >= 0 && from > end) {
            return true;
        }
        HttpURLConnection conn = null;
        try (RandomAccessFile raf = new RandomAccessFile(part, "rw")) {
            conn = open(task.url, from);
            if (end >= 0) {
                conn.setRequestProperty("Range", "bytes=" + from + "-" + end);
            } else if (from > 0) {
                conn.setRequestProperty("Range", "bytes=" + from + "-");
            }
            int code = conn.getResponseCode();
            if (code != 206 && code != 200) {
                throw new IllegalStateException("HTTP " + code);
            }
            long writeFrom = from;
            if (code == 200 && from > 0) {
                // 服务器忽略了 Range，只能从头写，重置这一段的进度
                writeFrom = 0;
                task.done -= task.segDone[index];
                task.segDone[index] = 0;
            }
            try (InputStream in = conn.getInputStream()) {
                raf.seek(writeFrom);
                byte[] buffer = new byte[BUFFER];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    if (!TaskRepo.STATE_RUNNING.equals(task.state)) {
                        return false;
                    }
                    raf.write(buffer, 0, read);
                    task.segDone[index] += read;
                    task.done += read;
                }
            }
            return true;
        } catch (Throwable t) {
            if (TaskRepo.STATE_RUNNING.equals(task.state)) {
                task.error = "分片 " + index + "：" + (t.getMessage() == null ? t.toString() : t.getMessage());
            }
            return false;
        } finally {
            if (conn != null) {
                conn.disconnect();
            }
        }
    }
    private HttpURLConnection open(String url, long offset) throws Exception {
        HttpURLConnection conn = (HttpURLConnection) new URL(url).openConnection();
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(30000);
        conn.setRequestProperty("User-Agent", UA);
        conn.setRequestProperty("Accept", "*/*");
        conn.setRequestProperty("Accept-Encoding", "identity");
        conn.setRequestProperty("Connection", "keep-alive");
        return conn;
    }

    /** 复制到系统「下载」目录（MediaStore），返回是否成功。 */
    private boolean publishToDownloads(TaskRepo.Task task, File source) {
        if (android.os.Build.VERSION.SDK_INT < 29) {
            return false;
        }
        Uri uri = null;
        try {
            ContentValues values = new ContentValues();
            values.put(MediaStore.Downloads.DISPLAY_NAME, task.name);
            values.put(MediaStore.Downloads.MIME_TYPE, mimeOf(task.name));
            values.put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS);
            values.put(MediaStore.Downloads.IS_PENDING, 1);
            uri = getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values);
            if (uri == null) {
                return false;
            }
            try (OutputStream out = getContentResolver().openOutputStream(uri);
                 FileInputStream in = new FileInputStream(source)) {
                if (out == null) {
                    return false;
                }
                byte[] buffer = new byte[256 * 1024];
                int read;
                while ((read = in.read(buffer)) != -1) {
                    out.write(buffer, 0, read);
                }
            }
            ContentValues done = new ContentValues();
            done.put(MediaStore.Downloads.IS_PENDING, 0);
            getContentResolver().update(uri, done, null, null);
            task.uri = uri.toString();
            return true;
        } catch (Throwable t) {
            task.error = "保存到下载目录失败：" + t.getMessage();
            if (uri != null) {
                try {
                    getContentResolver().delete(uri, null, null);
                } catch (Throwable ignored) {
                }
            }
            return false;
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
        return "application/octet-stream";
    }
    private void removeFiles(TaskRepo.Task task) {
        //noinspection ResultOfMethodCallIgnored
        TaskRepo.partFile(this, task).delete();
        //noinspection ResultOfMethodCallIgnored
        TaskRepo.finalFile(this, task).delete();
    }

    private void createChannel() {
        if (android.os.Build.VERSION.SDK_INT < 26) {
            return;
        }
        NotificationManager manager = getSystemService(NotificationManager.class);
        if (manager == null) {
            return;
        }
        NotificationChannel channel = new NotificationChannel(
            CHANNEL_ID, "下载任务", NotificationManager.IMPORTANCE_LOW);
        channel.setDescription("内置浏览器的下载任务");
        manager.createNotificationChannel(channel);
    }

    private Notification buildNotification() {
        Notification.Builder builder = android.os.Build.VERSION.SDK_INT >= 26
            ? new Notification.Builder(this, CHANNEL_ID)
            : new Notification.Builder(this);
        int active = 0;
        for (TaskRepo.Task task : TaskRepo.all()) {
            if (TaskRepo.STATE_RUNNING.equals(task.state)) {
                active++;
            }
        }
        return builder
            .setContentTitle("下载任务")
            .setContentText(active > 0 ? active + " 个任务进行中" : "暂无进行中的任务")
            .setSmallIcon(R.mipmap.ic_launcher)
            .setOngoing(true)
            .build();
    }

    private void updateNotification() {
        try {
            NotificationManager manager = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (manager != null) {
                manager.notify(NOTIFICATION_ID, buildNotification());
            }
        } catch (Throwable ignored) {
        }
    }

    @Override
    public IBinder onBind(Intent intent) {
        return null;
    }

    @Override
    public void onDestroy() {
        super.onDestroy();
        pool.shutdownNow();
    }
}
