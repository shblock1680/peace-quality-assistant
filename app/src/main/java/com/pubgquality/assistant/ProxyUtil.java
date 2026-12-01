package com.pubgquality.assistant;

import java.net.InetSocketAddress;
import java.net.Proxy;
import java.net.URL;
import java.net.URLConnection;

/** 应用内代理：设置里填 host:port（或 http://host:port），所有联网请求走它。 */
public final class ProxyUtil {

    private ProxyUtil() {
    }

    /** 解析出 Proxy，未配置返回 null。 */
    public static Proxy proxy() {
        String raw = ThemeUtil.proxy();
        if (raw == null) {
            return null;
        }
        raw = raw.trim();
        if (raw.isEmpty()) {
            return null;
        }
        raw = raw.replace("http://", "").replace("https://", "");
        // 兼容中文输入法打出的全角符号
        raw = raw.replace("。", ".").replace("．", ".").replace("：", ":")
            .replace("／", "/").replace(" ", "");
        int idx = raw.lastIndexOf(':');
        if (idx <= 0 || idx == raw.length() - 1) {
            return null;
        }
        try {
            String host = raw.substring(0, idx);
            int port = Integer.parseInt(raw.substring(idx + 1).trim());
            return new Proxy(Proxy.Type.HTTP, new InetSocketAddress(host, port));
        } catch (Throwable t) {
            return null;
        }
    }

    public static URLConnection open(URL url) throws Exception {
        Proxy proxy = proxy();
        return proxy == null ? url.openConnection() : url.openConnection(proxy);
    }

    public static String display() {
        String raw = ThemeUtil.proxy();
        return raw == null || raw.trim().isEmpty() ? "未设置（直连）" : raw;
    }
}
