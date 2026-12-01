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
            return name + "  ·  " + type + "  ·  " + server + ":" + port
                + (usable() ? "" : "  （需内核支持）");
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
        HttpURLConnection conn = (HttpURLConnection) ProxyUtil.openWithoutProxy(new URL(url));
        conn.setConnectTimeout(10000);
        conn.setReadTimeout(15000);
        conn.setRequestProperty("User-Agent", "clash-verge/v1.0");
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
        return sb.toString();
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
