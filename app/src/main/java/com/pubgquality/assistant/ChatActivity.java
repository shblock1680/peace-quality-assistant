package com.pubgquality.assistant;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;

import com.google.android.material.button.MaterialButton;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.nio.file.Files;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** 聊天页：支持纯聊天与 Agent（工具调用）两种模式。 */
public class ChatActivity extends AppCompatActivity {

    private static final String MODE_CHAT = "chat";
    private static final String MODE_AGENT = "agent";
    private static final int MAX_ROUNDS = 6;

    private LinearLayout messages;
    private ScrollView chatScroll;
    private EditText input;
    private MaterialButton btnSend;
    private MaterialButton btnWorkspace;
    private MaterialButton btnNewChat;
    private MaterialButton btnSessions;
    private String sessionId;
    private TextView aiStatus;
    private MaterialButton btnSwitchModel;

    /** 全局线程池：离开聊天界面后请求继续，不会被销毁。 */
    private static final ExecutorService IO = Executors.newCachedThreadPool();
    private boolean firstResume = true;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final List<String> modelCache = new ArrayList<>();
    private JSONArray history = new JSONArray();
    private boolean systemAdded = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_chat);
        StyleKit.apply(this);
        // 初始焦点留在页面容器，输入框只在用户主动点击后弹出键盘。
        findViewById(R.id.chatRoot).requestFocus();

        GlassNav.attach(this, GlassNav.TAB_AI);
        SwipePager.install(this, GlassNav.TAB_AI);

        if (ThemeUtil.isGlassStyle(this)) {
            android.view.View bottomBar = findViewById(R.id.chatBottomBar);
            if (bottomBar != null) {
                int extra = Math.round(96 * getResources().getDisplayMetrics().density);
                bottomBar.setPadding(bottomBar.getPaddingLeft(), bottomBar.getPaddingTop(),
                    bottomBar.getPaddingRight(), bottomBar.getPaddingBottom() + extra);
            }
        }
        messages = findViewById(R.id.messages);
        if (DemoMode.isDemo(this)) {
            // 等 onCreate 里其它控件初始化完成再插入演示对话
            messages.postDelayed(() -> {
                if (messages.getChildCount() == 0) {
                    addBubble("帮我把和平精英的画质拉到最高，帧率也提一下。", true);
                    addBubble("可以。我会通过 Shizuku 写入画质与帧率配置：画质上限 4、8 档帧率索引 8、MSAA 4 倍，写之前请先完全退出游戏。", false);
                    addBubble("已经帮你切换完成，进游戏就能看到效果。", false);
                }
            }, 700);
        }
        chatScroll = findViewById(R.id.chatScroll);
        input = findViewById(R.id.input);
        btnSend = findViewById(R.id.btnSend);
        btnWorkspace = findViewById(R.id.btnWorkspace);
        btnNewChat = findViewById(R.id.btnNewChat);
        btnSessions = findViewById(R.id.btnSessions);
        aiStatus = findViewById(R.id.aiStatus);
        btnSwitchModel = findViewById(R.id.btnSwitchModel);

        btnSend.setOnClickListener(v -> send());
        btnSwitchModel.setOnClickListener(v -> switchModel());
        btnWorkspace.setOnClickListener(v -> chooseWorkspace());
        btnNewChat.setOnClickListener(v -> confirmNewChat());
        btnSessions.setOnClickListener(v -> showSessionList());
        input.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEND) {
                send();
                return true;
            }
            return false;
        });

        refreshWorkspace();
        refreshStatus();
        ChatStore.migrateLegacy(this);
        sessionId = ChatStore.current(this);
        if (DemoMode.isDemo(this) && sessionId != null && ChatStore.load(this, sessionId).length() == 0) {
            ChatStore.append(this, sessionId, "user", "帮我把和平精英的画质拉到最高，帧率也提一下。");
            ChatStore.append(this, sessionId, "assistant", "可以。我会通过 Shizuku 写入画质与帧率配置：画质上限 4、8 档帧率索引 8、MSAA 4 倍，写之前请先完全退出游戏。");
            ChatStore.append(this, sessionId, "assistant", "已经帮你写入完成，进游戏就能看到效果。");
        }
        if (sessionId == null) {
            sessionId = ChatStore.create(this);
        }
        messages.post(() -> loadSession(sessionId));
        if (history.length() == 0) {
            if (!AiPrefs.configured(this)) {
                addBubble("还没配置 AI 接口。回设置页填好「接口地址 / API Key / 模型」再来。", false);
            } else {
                addBubble("你好，我是这个应用里的 AI 助手。点左下角可以切换「纯聊天 / Agent」——"
                    + "Agent 模式下我能读写手机文件、执行命令、调整这个应用的设置。", false);
            }
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshStatus();
        refreshWorkspace();
        if (firstResume) {
            firstResume = false;
        } else {
            String stored = ChatStore.current(this);
            boolean unchanged = sessionId == null ? stored == null : sessionId.equals(stored);
            if (!unchanged) {
                final String target = stored != null ? stored : ChatStore.create(this);
                sessionId = target;
                messages.post(() -> loadSession(target));
            }
        }
    }

    @Override
    protected void onPause() {
        // 离开 AI 页时收起键盘并释放输入框焦点，返回页面不会自动重新弹出。
        View root = findViewById(R.id.chatRoot);
        View focused = getCurrentFocus();
        if (focused != null) {
            focused.clearFocus();
        }
        root.requestFocus();
        android.view.inputmethod.InputMethodManager imm =
            (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        imm.hideSoftInputFromWindow(root.getWindowToken(), 0);
        super.onPause();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
    }

    // ------------------------------------------------------ 会话

    private void loadSession(final String id) {
        sessionId = id;
        final JSONArray empty = new JSONArray();
        history = empty;
        systemAdded = false;
        IO.execute(() -> {
            final JSONArray stored = ChatStore.load(this, id);
            main.post(() -> {
                if (!id.equals(sessionId)) {
                    return;
                }
                messages.removeAllViews();
                JSONArray fresh = new JSONArray();
                for (int i = 0; i < stored.length(); i++) {
                    JSONObject item = stored.optJSONObject(i);
                    if (item == null) {
                        continue;
                    }
                    String role = item.optString("role", "");
                    String content = item.optString("content", "");
                    if (content.isEmpty()) {
                        continue;
                    }
                    fresh.put(item);
                    addBubble(content, "user".equals(role));
                }
                history = fresh;
            });
        });
    }

    private void persist(String sid, String role, String content) {
        if (sid == null) {
            return;
        }
        ChatStore.append(this, sid, role, content);
    }

    private void confirmNewChat() {
        GlassDialog.confirm(this, "开启新会话", "保留当前会话，另起一段新对话？", "新会话", this::startNewChat);
    }

    private void startNewChat() {
        sessionId = ChatStore.create(this);
        ChatStore.setCurrent(this, sessionId);
        messages.post(() -> loadSession(sessionId));
        aiStatus.setText(AiPrefs.configured(this) ? AiPrefs.model(this) : "未配置");
        addBubble("已开始新会话，说吧。", false);
    }

    private void showSessionList() {
        final java.util.List<ChatStore.Session> sessions = ChatStore.list(this);
        if (sessions.isEmpty()) {
            toast("还没有会话");
            return;
        }
        String[] titles = new String[sessions.size()];
        int checked = -1;
        for (int i = 0; i < sessions.size(); i++) {
            ChatStore.Session session = sessions.get(i);
            titles[i] = session.title;
            if (session.id.equals(sessionId)) {
                checked = i;
            }
        }
        GlassDialog.list(this, "切换会话（" + sessions.size() + "）", titles, checked, true,
            "新会话", this::startNewChat, which -> sessionActions(sessions.get(which)));
    }

    /** 选中某个会话后：打开 / 删除。 */
    private void sessionActions(final ChatStore.Session session) {
        GlassDialog.list(this, session.title, new String[]{"打开", "删除该会话"}, -1, false,
            null, null, which -> {
                if (which == 0) {
                    ChatStore.setCurrent(this, session.id);
                    loadSession(session.id);
                } else {
                    confirmDeleteSession(session);
                }
            });
    }

    private void confirmDeleteSession(final ChatStore.Session session) {
        GlassDialog.confirm(this, "删除会话", "删除「" + session.title + "」？删除后无法恢复。", "删除", () -> {
            ChatStore.delete(this, session.id);
            if (session.id.equals(sessionId)) {
                String next = ChatStore.current(this);
                if (next == null) {
                    sessionId = ChatStore.create(this);
                } else {
                    sessionId = next;
                }
                messages.post(() -> loadSession(sessionId));
            }
            toast("已删除");
        });
    }
    // ------------------------------------------------------------ 工作区

    private boolean agentMode() {
        return MODE_AGENT.equals(AiPrefs.mode(this));
    }

    private void refreshWorkspace() {
        btnWorkspace.setText(agentMode() ? "Agent" : "纯聊天");
        btnWorkspace.setBackgroundTintList(android.content.res.ColorStateList.valueOf(
            themeColor(agentMode() ? "colorPrimary" : "colorSurfaceVariant", 0xFF5B9BFF)));
        btnWorkspace.setTextColor(agentMode()
            ? themeColor("colorOnPrimary", 0xFF0E1218)
            : themeColor("colorOnSurface", 0xFFE9EDF1));
    }

    private void chooseWorkspace() {
        String[] items = {"纯聊天（只对话，不碰手机）", "Agent（可读写文件 / 执行命令 / 改设置）"};
        int checked = agentMode() ? 1 : 0;
        GlassDialog.list(this, "工作区", items, checked, true, null, null, which -> {
            AiPrefs.setMode(this, which == 1 ? MODE_AGENT : MODE_CHAT);
            refreshWorkspace();
            addBubble(which == 1
                ? "已切到 Agent 模式：我会调用工具操作手机，每一步都会显示在对话里。"
                : "已切到纯聊天模式：只对话，不调用任何工具。", false);
        });
    }

    // -------------------------------------------------------------- 发送

    private void send() {
        String text = input.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        if (!AiPrefs.configured(this)) {
            toast("请先在设置里配置 AI 接口");
            return;
        }
        addBubble(text, true);
        input.setText("");
        if (agentMode()) {
            sendAgent(text);
        } else {
            sendChat(text);
        }
    }

    private void sendChat(String text) {
        final String sid = sessionId;
        try {
            history.put(new JSONObject().put("role", "user").put("content", text));
        } catch (Throwable ignored) {
        }
        persist(sessionId, "user", text);
        setBusy(true, "思考中…");
        IO.execute(() -> {
            try {
                JSONObject message = callModel(false);
                String reply = message.optString("content", "").trim();
                if (reply.isEmpty()) {
                    throw new IllegalStateException("回复为空");
                }
                history.put(new JSONObject().put("role", "assistant").put("content", reply));
                persist(sid, "assistant", reply);
                main.post(() -> {
                    addBubble(reply, false);
                    setBusy(false, null);
                });
            } catch (Throwable t) {
                String message = t.getMessage() == null ? String.valueOf(t) : t.getMessage();
                main.post(() -> {
                    addBubble("调用失败：" + message, false);
                    setBusy(false, null);
                });
            }
        });
    }

    /** Agent：模型可以多轮调用工具，直到给出最终回答。 */
    private void sendAgent(String text) {
        final String sid = sessionId;
        try {
            history.put(new JSONObject().put("role", "user").put("content", text));
        } catch (Throwable ignored) {
        }
        persist(sessionId, "user", text);
        ensureSystem();
        IO.execute(() -> {
            for (int round = 0; round < MAX_ROUNDS; round++) {
                main.post(() -> setBusy(true, "思考中…"));
                JSONObject message;
                try {
                    message = callModel(true);
                } catch (Throwable t) {
                    String error = t.getMessage() == null ? String.valueOf(t) : t.getMessage();
                    main.post(() -> {
                        addBubble("调用失败：" + error, false);
                        setBusy(false, null);
                    });
                    return;
                }
                String content = message.optString("content", "").trim();
                JSONArray calls = message.optJSONArray("tool_calls");
                if (calls == null || calls.length() == 0) {
                    try {
                        history.put(message);
                    } catch (Throwable ignored) {
                    }
                    persist(sid, "assistant", content);
                    String finalContent = content.isEmpty() ? "（模型没有返回内容）" : content;
                    main.post(() -> {
                        addBubble(finalContent, false);
                        setBusy(false, null);
                    });
                    return;
                }
                try {
                    history.put(message);
                } catch (Throwable ignored) {
                }
                int handled = 0;
                for (int i = 0; i < calls.length() && handled < 4; i++) {
                    JSONObject call = calls.optJSONObject(i);
                    if (call == null) {
                        continue;
                    }
                    handled++;
                    String id = call.optString("id", "call_" + i);
                    JSONObject function = call.optJSONObject("function");
                    String name = function == null ? "" : function.optString("name", "");
                    String argsText = function == null ? "{}" : function.optString("arguments", "{}");
                    JSONObject args;
                    try {
                        args = new JSONObject(argsText.isEmpty() ? "{}" : argsText);
                    } catch (Throwable t) {
                        args = new JSONObject();
                    }
                    main.post(() -> setBusy(true, "执行 " + name + "…"));
                    String result = AgentTools.execute(this, name, args);
                    try {
                        history.put(new JSONObject()
                            .put("role", "tool")
                            .put("tool_call_id", id)
                            .put("content", result));
                    } catch (Throwable ignored) {
                    }
                    String shown = "🔧 " + name + " → " + shorten(result, 500);
                    main.post(() -> addToolBubble(shown));
                }
            }
            main.post(() -> {
                addBubble("已达到单轮最大步数（" + MAX_ROUNDS + "），先停在这里。可以让我继续下一步。", false);
                setBusy(false, null);
            });
        });
    }

    private void ensureSystem() {
        if (systemAdded) {
            return;
        }
        try {
            JSONArray next = new JSONArray();
            next.put(new JSONObject()
                .put("role", "system")
                .put("content", "你是运行在 Android 手机里的助手，可以调用工具：shell（通过 Shizuku 以 shell 身份执行命令）、"
                    + "read_file、write_file、list_files、app_action（set_model / set_accent / set_mode / "
                    + "apply_injection / remove_injection / launch_game）。"
                    + "需要确认设备状态时先用工具查，再回答。涉及删除、覆盖、改系统设置的操作，先说明会做什么。"
                    + "用中文回答，简洁直接。"));
            for (int i = 0; i < history.length(); i++) {
                next.put(history.get(i));
            }
            history = next;
            systemAdded = true;
        } catch (Throwable ignored) {
        }
    }

    // ------------------------------------------------------------ 接口调用

    private JSONObject callModel(boolean withTools) throws Exception {
        JSONObject body = new JSONObject();
        body.put("model", AiPrefs.model(this));
        body.put("messages", history);
        body.put("stream", false);
        if (withTools) {
            body.put("tools", buildTools());
        }

        HttpURLConnection conn = (HttpURLConnection) ProxyUtil.open(new URL(AiPrefs.url(this)));
        conn.setRequestMethod("POST");
        conn.setConnectTimeout(20000);
        conn.setReadTimeout(90000);
        conn.setDoOutput(true);
        conn.setRequestProperty("Content-Type", "application/json; charset=utf-8");
        conn.setRequestProperty("Authorization", "Bearer " + AiPrefs.apiKey(this));
        try (OutputStream out = conn.getOutputStream()) {
            out.write(body.toString().getBytes(StandardCharsets.UTF_8));
        }
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        String response = stream == null ? "" : AiApi.readAll(stream);
        if (code < 200 || code >= 300) {
            throw new IllegalStateException("HTTP " + code + " · " + AiApi.shorten(response));
        }
        JSONObject json = new JSONObject(response);
        JSONArray choices = json.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            throw new IllegalStateException("响应里没有 choices · " + AiApi.shorten(response));
        }
        JSONObject message = choices.optJSONObject(0).optJSONObject("message");
        if (message == null) {
            throw new IllegalStateException("响应里没有 message · " + AiApi.shorten(response));
        }
        return message;
    }

    private JSONArray buildTools() throws Exception {
        JSONArray tools = new JSONArray();
        tools.put(function("shell",
            "在手机上执行 shell 命令（Shizuku，通常为 shell 身份）。用于查看设备、读写系统可访问的文件。",
            schema("command", "string", "要执行的命令，例如 ls -la /sdcard/Download")));
        tools.put(function("read_file",
            "读取一个文本文件的内容。",
            schema("path", "string", "文件的绝对路径")));
        tools.put(function("write_file",
            "把文本写入文件（覆盖已有内容）。",
            union(schema("path", "string", "文件的绝对路径"),
                schema("content", "string", "要写入的文本"))));
        tools.put(function("list_files",
            "列出目录内容。",
            schema("path", "string", "目录绝对路径，默认 /sdcard")));
        tools.put(function("app_action",
            "调整本应用的设置或执行内置动作。",
            union(schema("action", "string",
                "set_model | set_accent | set_mode | apply_injection | remove_injection | launch_game | export_apk"),
                schema("value", "string", "动作参数，例如 deepseek-chat / blue / dark；可留空"))));
        return tools;
    }

    private static JSONObject function(String name, String description, JSONObject parameters) throws Exception {
        return new JSONObject()
            .put("type", "function")
            .put("function", new JSONObject()
                .put("name", name)
                .put("description", description)
                .put("parameters", parameters));
    }

    private static JSONObject schema(String key, String type, String description) throws Exception {
        return new JSONObject()
            .put("type", "object")
            .put("properties", new JSONObject().put(key, new JSONObject()
                .put("type", type)
                .put("description", description)))
            .put("required", new JSONArray().put(key));
    }

    private static JSONObject union(JSONObject first, JSONObject second) throws Exception {
        JSONObject properties = new JSONObject();
        for (String key : new String[] {"path", "content", "action", "value"}) {
            if (first.optJSONObject("properties").has(key)) {
                properties.put(key, first.optJSONObject("properties").optJSONObject(key));
            }
            if (second.optJSONObject("properties").has(key)) {
                properties.put(key, second.optJSONObject("properties").optJSONObject(key));
            }
        }
        JSONArray required = new JSONArray();
        for (int i = 0; i < first.getJSONArray("required").length(); i++) {
            required.put(first.getJSONArray("required").getString(i));
        }
        for (int i = 0; i < second.getJSONArray("required").length(); i++) {
            required.put(second.getJSONArray("required").getString(i));
        }
        return new JSONObject()
            .put("type", "object")
            .put("properties", properties)
            .put("required", required);
    }

    // ------------------------------------------------------------ 模型切换

    private void switchModel() {
        if (!AiPrefs.configured(this)) {
            toast("请先在设置里配置 AI 接口");
            startActivity(new android.content.Intent(this, SettingsActivity.class));
            return;
        }
        if (!modelCache.isEmpty()) {
            showModelPicker(modelCache);
            return;
        }
        aiStatus.setText("拉取中…");
        IO.execute(() -> {
            try {
                List<String> models = AiApi.fetchModels(AiPrefs.url(this), AiPrefs.apiKey(this));
                modelCache.clear();
                modelCache.addAll(models);
                main.post(() -> {
                    aiStatus.setText(AiPrefs.model(this));
                    showModelPicker(models);
                });
            } catch (Throwable t) {
                String message = t.getMessage() == null ? String.valueOf(t) : t.getMessage();
                main.post(() -> {
                    aiStatus.setText(AiPrefs.model(this));
                    addBubble("拉取模型失败：" + message, false);
                });
            }
        });
    }

    private void showModelPicker(List<String> models) {
        String[] items = models.toArray(new String[0]);
        int checked = models.indexOf(AiPrefs.model(this));
        GlassDialog.list(this, "选择模型（共 " + items.length + " 个）", items,
            checked < 0 ? -1 : checked, true, null, null, which -> {
                String picked = items[which];
                AiPrefs.save(this, AiPrefs.url(this), AiPrefs.apiKey(this), picked);
                aiStatus.setText(picked);
                addBubble("已切换模型：" + picked, false);
            });
    }

    // ---------------------------------------------------------------- UI

    private void refreshStatus() {
        aiStatus.setText(AiPrefs.configured(this) ? AiPrefs.model(this) : "未配置");
    }

    private void setBusy(boolean busy, String label) {
        btnSend.setEnabled(!busy);
        btnWorkspace.setEnabled(!busy);
        if (busy) {
            aiStatus.setText(label == null ? "处理中…" : label);
        } else {
            refreshStatus();
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }

    private void addBubble(String text, boolean user) {
        TextView bubble = new TextView(this);
        bubble.setText(text);
        bubble.setTextSize(14);
        bubble.setTextIsSelectable(true);
        bubble.setTextColor(user ? StyleKit.onPrimary(this) : StyleKit.onSurface(this));
        if (ThemeUtil.isGlassStyle(this)) {
            bubble.setTextColor(user
                ? themeColor("colorOnPrimary", 0xFF0E1218)
                : themeColor("colorOnSurface", 0xFFE9EDF1));
            bubble.setBackgroundResource(user ? R.drawable.bubble_user : R.drawable.bubble_ai);
        } else {
            android.graphics.drawable.GradientDrawable background =
                new android.graphics.drawable.GradientDrawable();
            background.setColor(user ? StyleKit.primary(this) : StyleKit.surfaceVariant(this));
            background.setCornerRadius(dp(16));
            bubble.setBackground(background);
        }
        int px = dp(12);
        bubble.setPadding(px, dp(8), px, dp(8));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(6);
        params.gravity = user ? Gravity.END : Gravity.START;
        if (user) {
            params.leftMargin = dp(48);
        } else {
            params.rightMargin = dp(48);
        }
        messages.addView(bubble, params);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    /** 工具调用回显：更小、等宽，便于和对话区分。 */
    private void addToolBubble(String text) {
        TextView bubble = new TextView(this);
        bubble.setText(text);
        bubble.setTextSize(11);
        bubble.setTypeface(android.graphics.Typeface.MONOSPACE);
        bubble.setTextColor(themeColor("colorOnSurfaceVariant", 0xFF98A2AE));
        bubble.setBackgroundColor(0x00000000);
        bubble.setTextIsSelectable(true);
        bubble.setPadding(dp(8), dp(2), dp(8), dp(2));

        LinearLayout.LayoutParams params = new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        params.topMargin = dp(2);
        messages.addView(bubble, params);
        chatScroll.post(() -> chatScroll.fullScroll(View.FOCUS_DOWN));
    }

    private static String shorten(String text, int max) {
        if (text == null) {
            return "";
        }
        String oneLine = text.replace('\n', ' ').trim();
        return oneLine.length() > max ? oneLine.substring(0, max) + "…" : oneLine;
    }

    /** 按属性名解析当前主题里的颜色（避免非传递 R 类导致的编译期符号问题）。 */
    private int themeColor(String name, int fallback) {
        int id = getResources().getIdentifier(name, "attr", getPackageName());
        if (id != 0) {
            TypedValue value = new TypedValue();
            if (getTheme().resolveAttribute(id, value, true)) {
                return value.data;
            }
        }
        return fallback;
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }
}
