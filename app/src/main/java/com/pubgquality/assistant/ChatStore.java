package com.pubgquality.assistant;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** 多会话聊天存储：每个会话一个 JSON 文件，索引存 index.json。 */
public final class ChatStore {

    private static final String PREFS = "chat";
    private static final String KEY_CURRENT = "current_session";

    public static final class Session {
        public String id;
        public String title;
        public long updatedAt;
    }

    private ChatStore() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static File dir(Context context) {
        File dir = new File(context.getFilesDir(), "chats");
        if (!dir.exists()) {
            //noinspection ResultOfMethodCallIgnored
            dir.mkdirs();
        }
        return dir;
    }

    private static File sessionFile(Context context, String id) {
        return new File(dir(context), id + ".json");
    }

    private static File indexFile(Context context) {
        return new File(dir(context), "index.json");
    }

    public static String current(Context context) {
        String id = prefs(context).getString(KEY_CURRENT, null);
        if (id != null && sessionFile(context, id).exists()) {
            return id;
        }
        return null;
    }

    public static void setCurrent(Context context, String id) {
        prefs(context).edit().putString(KEY_CURRENT, id).apply();
    }

    public static String create(Context context) {
        String id = "s" + System.currentTimeMillis();
        String title = "新会话 " + new SimpleDateFormat("MM-dd HH:mm", Locale.US).format(new Date());
        save(context, id, title, new JSONArray());
        setCurrent(context, id);
        return id;
    }

    public static List<Session> list(Context context) {
        List<Session> sessions = new ArrayList<>();
        try {
            File file = indexFile(context);
            if (!file.exists()) {
                return sessions;
            }
            JSONArray array = new JSONArray(
                new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                Session session = new Session();
                session.id = item.optString("id", "");
                session.title = item.optString("title", "会话");
                session.updatedAt = item.optLong("updatedAt", 0);
                if (!session.id.isEmpty() && sessionFile(context, session.id).exists()) {
                    sessions.add(session);
                }
            }
        } catch (Throwable ignored) {
        }
        Collections.sort(sessions, (a, b) -> Long.compare(b.updatedAt, a.updatedAt));
        return sessions;
    }

    public static JSONArray load(Context context, String id) {
        try {
            File file = sessionFile(context, id);
            if (!file.exists()) {
                return new JSONArray();
            }
            JSONObject json = new JSONObject(
                new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            JSONArray messages = json.optJSONArray("messages");
            return messages == null ? new JSONArray() : messages;
        } catch (Throwable t) {
            return new JSONArray();
        }
    }

    /** 追加一条消息并更新索引标题/时间。 */
    public static void append(Context context, String id, String role, String content) {
        if (content == null || content.trim().isEmpty()) {
            return;
        }
        try {
            JSONArray messages = load(context, id);
            messages.put(new JSONObject().put("role", role).put("content", content));
            String title = titleOf(context, id);
            if ("新会话".equals(title) || title.startsWith("新会话 ") || title.isEmpty()) {
                String text = content.replace('\n', ' ').trim();
                title = text.length() > 18 ? text.substring(0, 18) + "…" : text;
            }
            save(context, id, title, messages);
        } catch (Throwable ignored) {
        }
    }

    private static String titleOf(Context context, String id) {
        try {
            File file = sessionFile(context, id);
            if (!file.exists()) {
                return "";
            }
            JSONObject json = new JSONObject(
                new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            return json.optString("title", "");
        } catch (Throwable t) {
            return "";
        }
    }

    public static void save(Context context, String id, String title, JSONArray messages) {
        try {
            JSONObject json = new JSONObject()
                .put("id", id)
                .put("title", title)
                .put("updatedAt", System.currentTimeMillis())
                .put("messages", messages);
            try (FileOutputStream fos = new FileOutputStream(sessionFile(context, id))) {
                fos.write(json.toString().getBytes(StandardCharsets.UTF_8));
            }
            updateIndex(context, id, title);
        } catch (Throwable ignored) {
        }
    }

    private static void updateIndex(Context context, String id, String title) {
        try {
            JSONArray array = new JSONArray();
            File file = indexFile(context);
            if (file.exists()) {
                array = new JSONArray(
                    new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            }
            JSONArray next = new JSONArray();
            boolean found = false;
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item == null) {
                    continue;
                }
                if (id.equals(item.optString("id", ""))) {
                    found = true;
                    next.put(new JSONObject()
                        .put("id", id)
                        .put("title", title)
                        .put("updatedAt", System.currentTimeMillis()));
                } else {
                    next.put(item);
                }
            }
            if (!found) {
                next.put(new JSONObject()
                    .put("id", id)
                    .put("title", title)
                    .put("updatedAt", System.currentTimeMillis()));
            }
            try (FileOutputStream fos = new FileOutputStream(indexFile(context))) {
                fos.write(next.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Throwable ignored) {
        }
    }

    /** 删除一个会话（文件 + 索引项）。 */
    public static void delete(Context context, String id) {
        try {
            //noinspection ResultOfMethodCallIgnored
            sessionFile(context, id).delete();
            JSONArray array = new JSONArray();
            File file = indexFile(context);
            if (file.exists()) {
                array = new JSONArray(
                    new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8));
            }
            JSONArray next = new JSONArray();
            for (int i = 0; i < array.length(); i++) {
                JSONObject item = array.optJSONObject(i);
                if (item != null && !id.equals(item.optString("id", ""))) {
                    next.put(item);
                }
            }
            try (FileOutputStream fos = new FileOutputStream(indexFile(context))) {
                fos.write(next.toString().getBytes(StandardCharsets.UTF_8));
            }
            if (id.equals(current(context))) {
                prefs(context).edit().remove(KEY_CURRENT).apply();
            }
        } catch (Throwable ignored) {
        }
    }

    /** 清空所有会话与旧版记录。 */
    public static void clearAll(Context context) {
        try {
            File dir = dir(context);
            File[] files = dir.listFiles();
            if (files != null) {
                for (File file : files) {
                    //noinspection ResultOfMethodCallIgnored
                    file.delete();
                }
            }
            prefs(context).edit().remove(KEY_CURRENT).apply();
            //noinspection ResultOfMethodCallIgnored
            new File(context.getFilesDir(), "chat_history.json").delete();
        } catch (Throwable ignored) {
        }
    }

    /** 把旧版单文件聊天记录迁移成一个会话。 */
    public static void migrateLegacy(Context context) {
        File legacy = new File(context.getFilesDir(), "chat_history.json");
        if (!legacy.exists() || !list(context).isEmpty()) {
            return;
        }
        try {
            JSONArray messages = new JSONArray(
                new String(Files.readAllBytes(legacy.toPath()), StandardCharsets.UTF_8));
            if (messages.length() == 0) {
                return;
            }
            String id = create(context);
            String title = "旧会话";
            for (int i = 0; i < messages.length(); i++) {
                JSONObject item = messages.optJSONObject(i);
                if (item != null && "user".equals(item.optString("role"))) {
                    String text = item.optString("content", "").replace('\n', ' ').trim();
                    title = text.length() > 18 ? text.substring(0, 18) + "…" : text;
                    break;
                }
            }
            save(context, id, title, messages);
            setCurrent(context, id);
            //noinspection ResultOfMethodCallIgnored
            legacy.delete();
        } catch (Throwable ignored) {
        }
    }
}
