package com.pubgquality.assistant;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** 下载任务的内存 + 持久化存储（服务与界面共用）。 */
public final class TaskRepo {

    public static final String STATE_RUNNING = "running";
    public static final String STATE_PAUSED = "paused";
    public static final String STATE_DONE = "done";
    public static final String STATE_FAILED = "failed";
    public static final String STATE_CANCELED = "canceled";

    public static final class Task {
        public String id;
        public String url;
        public String name;
        public long total;
        public long done;
        public String state = STATE_RUNNING;
        public String error = "";
        /** 发布到系统「下载」目录后的 MediaStore URI。 */
        public String uri = "";
        public long speed; // bytes per second, 仅界面计算用
        /** 分片数；1 表示单连接。 */
        public int segCount = 1;
        /** 每个分片已下载的字节数。 */
        public long[] segDone = new long[1];

        /** 各分片进度之和。 */
        public long downloaded() {
            long sum = 0;
            for (long value : segDone) {
                sum += value;
            }
            return sum;
        }

        String toJson() {
            try {
                return new JSONObject()
                    .put("id", id)
                    .put("url", url)
                    .put("name", name)
                    .put("total", total)
                    .put("done", done)
                    .put("state", state)
                    .put("error", error)
                    .put("uri", uri)
                    .put("segCount", segCount)
                    .put("segDone", toArray(segDone))
                    .toString();
            } catch (Throwable t) {
                return "{}";
            }
        }

        private static JSONArray toArray(long[] values) {
            JSONArray array = new JSONArray();
            for (long value : values) {
                array.put(value);
            }
            return array;
        }

        static Task fromJson(JSONObject json) {
            Task task = new Task();
            task.id = json.optString("id", "");
            task.url = json.optString("url", "");
            task.name = json.optString("name", "file");
            task.total = json.optLong("total", 0);
            task.done = json.optLong("done", 0);
            task.state = json.optString("state", STATE_PAUSED);
            task.error = json.optString("error", "");
            task.uri = json.optString("uri", "");
            task.segCount = Math.max(1, json.optInt("segCount", 1));
            JSONArray done = json.optJSONArray("segDone");
            long[] values = new long[task.segCount];
            if (done != null) {
                for (int i = 0; i < Math.min(task.segCount, done.length()); i++) {
                    values[i] = done.optLong(i, 0);
                }
            }
            task.segDone = values;
            return task;
        }
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static SharedPreferences prefs;

    private TaskRepo() {
    }

    public static synchronized void init(Context context) {
        if (prefs != null) {
            return;
        }
        prefs = context.getSharedPreferences("downloads", Context.MODE_PRIVATE);
        TASKS.clear();
        try {
            JSONArray array = new JSONArray(prefs.getString("tasks", "[]"));
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null) {
                    TASKS.add(Task.fromJson(item));
                }
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized List<Task> all() {
        return new ArrayList<>(TASKS);
    }

    public static synchronized Task get(String id) {
        for (Task task : TASKS) {
            if (task.id.equals(id)) {
                return task;
            }
        }
        return null;
    }

    public static synchronized Task add(Context context, String url, String name) {
        init(context);
        Task task = new Task();
        task.id = UUID.randomUUID().toString().substring(0, 8);
        task.url = url;
        task.name = name == null || name.trim().isEmpty() ? "download_" + task.id : name.trim();
        task.state = STATE_RUNNING;
        TASKS.add(0, task);
        save();
        return task;
    }

    public static synchronized void remove(String id) {
        Task task = get(id);
        if (task != null) {
            TASKS.remove(task);
            save();
        }
    }

    public static synchronized void save() {
        if (prefs == null) {
            return;
        }
        JSONArray array = new JSONArray();
        for (Task task : TASKS) {
            try {
                array.put(new JSONObject(task.toJson()));
            } catch (Throwable ignored) {
            }
        }
        prefs.edit().putString("tasks", array.toString()).apply();
    }

    public static File dir(Context context) {
        File dir = context.getExternalFilesDir(android.os.Environment.DIRECTORY_DOWNLOADS);
        if (dir == null) {
            dir = new File(context.getFilesDir(), "downloads");
        }
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    public static File partFile(Context context, Task task) {
        return new File(dir(context), task.name + ".part");
    }

    public static File finalFile(Context context, Task task) {
        return new File(dir(context), task.name);
    }
}
