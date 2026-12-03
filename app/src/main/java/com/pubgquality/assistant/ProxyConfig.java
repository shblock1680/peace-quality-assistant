package com.pubgquality.assistant;

import android.content.Context;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;

/**
 * 订阅解析（精简版）：支持 Clash / Clash.Meta 订阅里 `proxies:` 下的
 * 块写法与 flow 写法（- {name: x, type: http, server: h, port: 1}）。
 * 仅把信息读出来用于节点选择，真正转发依赖节点类型。
 */
public final class ProxyConfig {

    public static final class Node {
        public String name = "";
        public String type = "";
        public String server = "";
        public int port = 0;

        public boolean usable() {
            return port > 0 && !server.isEmpty()
                && ("http".equalsIgnoreCase(type) || "socks5".equalsIgnoreCase(type)
                    || "socks".equalsIgnoreCase(type));
        }

        public String label() {
            return name + "  ·  " + type + "  ·  " + server + ":" + port;
        }

        public String serialize() {
            return name + "\u0001" + type + "\u0001" + server + "\u0001" + port;
        }

        public static Node parse(String raw) {
            if (raw == null || !raw.contains("\u0001")) {
                return null;
            }
            String[] parts = raw.split("\u0001", -1);
            if (parts.length < 4) {
                return null;
            }
            Node node = new Node();
            node.name = parts[0];
            node.type = parts[1];
            node.server = parts[2];
            try {
                node.port = Integer.parseInt(parts[3].trim());
            } catch (Throwable t) {
                node.port = 0;
            }
            return node;
        }
    }

    private ProxyConfig() {
    }

    /** 拉取订阅文本。 */
    public static String fetch(String url) throws Exception {
        return fetch(url, null);
    }

    /** 拉取订阅并解析 subscription-userinfo（上传/下载/总量）。 */
    public static String fetch(String url, android.content.Context context) throws Exception {
        String[] agents = {"clash-verge/v1.7.7", "Clash/v1.18.0", "clash.meta/v1.18.0"};
        Throwable lastError = null;
        for (String agent : agents) {
            String result = null;
            try {
                result = fetchOnce(url, agent, context);
            } catch (Throwable t) {
                lastError = t;
                try {
                    // 直连被拦（如机场按 IP 拒绝）时，尝试系统的全局代理
                    result = fetchOnce(url, agent, context, true);
                } catch (Throwable t2) {
                    lastError = t2;
                }
            }
            String info = lastUserInfo;
            if (result != null && (context == null || (info != null && !info.isEmpty()))) {
                return result;
            }
            if (result != null) {
                if (lastResult == null) {
                    lastResult = result;
                }
            }
        }
        if (lastResult != null) {
            return lastResult;
        }
        if (lastError != null) {
            throw new IllegalStateException(lastError.getMessage());
        }
        return "";
    }

    private static String lastResult;
    private static String lastUserInfo;

    private static String fetchOnce(String url, String userAgent, android.content.Context context) throws Exception {
        return fetchOnce(url, userAgent, context, false);
    }

    private static String fetchOnce(String url, String userAgent, android.content.Context context,
                                   boolean useSystemProxy) throws Exception {
        java.net.URL target = new URL(url);
        HttpURLConnection conn = useSystemProxy
            ? (HttpURLConnection) target.openConnection()
            : (HttpURLConnection) ProxyUtil.openWithoutProxy(target);
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", userAgent);
        conn.setRequestProperty("Accept", "*/*");
        conn.setRequestProperty("Accept-Language", "zh-CN,zh;q=0.9,en;q=0.8");
        String userInfo = conn.getHeaderField("subscription-userinfo");
        lastUserInfo = userInfo;
        if (conn.getResponseCode() != 200) {
            throw new IllegalStateException("HTTP " + conn.getResponseCode());
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(conn.getInputStream(), "UTF-8"))) {
            String line;
            while ((line = reader.readLine()) != null) {
                sb.append(line).append('\n');
            }
        }
        conn.disconnect();
        if (context != null && userInfo != null) {
            parseUserInfo(context, userInfo);
        }
        lastResult = sb.toString();
        return sb.toString();
    }

    /** 解析 upload=1; download=2; total=3; expire=4 这类头。 */
    private static void parseUserInfo(android.content.Context context, String raw) {
        long total = 0L;
        long used = 0L;
        for (String part : raw.split(";")) {
            String[] kv = part.trim().split("=", 2);
            if (kv.length != 2) {
                continue;
            }
            try {
                long value = Long.parseLong(kv[1].trim());
                if ("total".equals(kv[0].trim())) {
                    total = value;
                } else if ("upload".equals(kv[0].trim()) || "download".equals(kv[0].trim())) {
                    used += value;
                }
            } catch (Throwable ignored) {
            }
        }
        if (total > 0) {
            ThemeUtil.setTraffic(context, total, Math.max(0L, used));
        }
    }

    /** 解析 proxies 列表。 */
    public static List<Node> parse(String yaml) {
        List<Node> nodes = new ArrayList<>();
        if (yaml == null) {
            return nodes;
        }
        String[] lines = yaml.split("\n");
        Node current = null;
        boolean inProxies = false;
        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (!inProxies) {
                if (line.startsWith("proxies:")) {
                    inProxies = true;
                    String rest = line.substring("proxies:".length()).trim();
                    if (rest.startsWith("[")) {
                        parseFlowList(rest, nodes);
                        return nodes;
                    }
                }
                continue;
            }
            if (!line.startsWith("-") && !rawLine.startsWith(" ") && !rawLine.startsWith("-")) {
                break;
            }
            if (line.startsWith("-")) {
                if (current != null) {
                    nodes.add(current);
                }
                String rest = line.substring(1).trim();
                current = new Node();
                if (rest.startsWith("{")) {
                    parseFlowMap(rest, current);
                    nodes.add(current);
                    current = null;
                } else if (!rest.isEmpty()) {
                    applyKeyValue(rest, current);
                }
            } else if (current != null) {
                applyKeyValue(line, current);
            }
        }
        if (current != null) {
            nodes.add(current);
        }
        List<Node> result = new ArrayList<>();
        for (Node node : nodes) {
            if (!node.name.isEmpty()) {
                result.add(node);
            }
        }
        return result;
    }

    private static void parseFlowList(String text, List<Node> nodes) {
        String inner = text.substring(1, text.endsWith("]") ? text.length() - 1 : text.length());
        for (String item : inner.split("\\},\\s*\\{")) {
            String body = item.replace("{", "").replace("}", "").trim();
            Node node = new Node();
            parseFlowMap(body, node);
            if (!node.name.isEmpty()) {
                nodes.add(node);
            }
        }
    }

    private static void parseFlowMap(String text, Node node) {
        String body = text.replace("{", "").replace("}", "").trim();
        for (String part : body.split(",")) {
            applyKeyValue(part.trim(), node);
        }
    }

    private static void applyKeyValue(String part, Node node) {
        int idx = part.indexOf(':');
        if (idx <= 0) {
            return;
        }
        String key = part.substring(0, idx).trim().toLowerCase();
        String value = part.substring(idx + 1).trim();
        if (value.startsWith("\"") && value.endsWith("\"") && value.length() > 1) {
            value = value.substring(1, value.length() - 1);
        } else if (value.startsWith("'") && value.endsWith("'") && value.length() > 1) {
            value = value.substring(1, value.length() - 1);
        }
        switch (key) {
            case "name":
                node.name = value;
                break;
            case "type":
                node.type = value;
                break;
            case "server":
                node.server = value;
                break;
            case "port":
                try {
                    node.port = Integer.parseInt(value);
                } catch (Throwable ignored) {
                }
                break;
            default:
                break;
        }
    }
}
