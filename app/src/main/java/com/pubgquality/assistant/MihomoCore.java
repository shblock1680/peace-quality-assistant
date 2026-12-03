package com.pubgquality.assistant;

import android.content.Context;
import android.os.Build;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.GZIPInputStream;

/** 内置 mihomo 内核：解压、写配置、启动/停止。 */
public final class MihomoCore {

    private static Process process;
    private static final List<String> LOG = new ArrayList<>();

    private MihomoCore() {
    }

    public static String abiTag() {
        for (String abi : Build.SUPPORTED_ABIS) {
            if ("arm64-v8a".equals(abi) || "armeabi-v7a".equals(abi) || "x86_64".equals(abi)
                || "x86".equals(abi)) {
                return "arm64-v8a".equals(abi) || "x86_64".equals(abi) || "armeabi-v7a".equals(abi)
                    ? abi : "x86_64";
            }
        }
        return "arm64-v8a";
    }

    /** 首次运行时把 assets 里的 gz 解压成可执行文件。 */
    public static File ensureBinary(Context context) throws Exception {
        // 直接用打包的 libmihomo.so（nativeLibraryDir 可执行），避免 app data 目录 noexec
        File lib = new File(context.getApplicationInfo().nativeLibraryDir, "libmihomo.so");
        if (lib.exists() && lib.length() > 1024 * 1024) {
            return lib;
        }
        // 兜底：从 assets 解压（老版本路径）
        File bin = new File(context.getFilesDir(), "mihomo");
        if (bin.exists() && bin.length() > 1024 * 1024) {
            return bin;
        }
        throw new IllegalStateException("找不到 mihomo 内核（" + context.getApplicationInfo().nativeLibraryDir + "）");
    }
    public static synchronized boolean running() {
        return process != null && process.isAlive();
    }

    public static List<String> log() {
        return LOG;
    }

    /** 生成配置：订阅原文 + 强制 mixed-port / 选中节点优先 / tun fd。 */
    public static File writeConfig(Context context, String rawYaml, String nodeName, int tunFd) throws Exception {
        File config = new File(context.getFilesDir(), "mihomo-config.yaml");
        StringBuilder sb = new StringBuilder();
        sb.append("mixed-port: 7890\n");
        sb.append("allow-lan: false\n");
        sb.append("mode: rule\n");
        sb.append("log-level: info\n");
        sb.append("external-controller: 127.0.0.1:9090\n");
        sb.append("geo-auto-update: false\n");
        sb.append("geodata-mode: false\n");
        if (tunFd >= 0) {
            sb.append("tun:\n");
            sb.append("  enable: true\n");
            sb.append("  file-descriptor: ").append(tunFd).append('\n');
            sb.append("  stack: system\n");
            sb.append("  auto-route: false\n");
            sb.append("  auto-detect-interface: false\n");
        }        sb.append("dns:\n");
        sb.append("  enable: true\n");
        sb.append("  listen: 127.0.0.1:1053\n");
        sb.append("  ipv6: false\n");
        sb.append("  enhanced-mode: fake-ip\n");
        sb.append("  fake-ip-range: 198.18.0.1/16\n");
        sb.append("  nameserver:\n    - 223.5.5.5\n    - 119.29.29.29\n");
        sb.append("  fallback:\n    - 8.8.8.8\n    - 1.1.1.1\n");
        sb.append('\n');
        sb.append(sanitizeSubscription(rawYaml, nodeName));
        try (FileOutputStream out = new FileOutputStream(config)) {
            out.write(sb.toString().getBytes("UTF-8"));
        }
        return config;
    }

    /** 只保留 proxies / rules，重建 proxy-groups，保证选中节点在最前。 */
    private static String sanitizeSubscription(String raw, String nodeName) {
        if (raw == null) {
            return "proxies: []\nrules:\n  - MATCH,DIRECT\n";
        }
        String text = raw.replace("\r\n", "\n");
        int start = indexOfTopLevel(text, "proxies:");
        if (start < 0) {
            return "proxies: []\nrules:\n  - MATCH,DIRECT\n";
        }
        int end = indexOfTopLevel(text, "proxy-groups:");
        int rulesAt = indexOfTopLevel(text, "rules:");
        int stop = text.length();
        int firstNext = Integer.MAX_VALUE;
        if (end > start) {
            firstNext = Math.min(firstNext, end);
        }
        if (rulesAt > start) {
            firstNext = Math.min(firstNext, rulesAt);
        }
        if (firstNext != Integer.MAX_VALUE) {
            stop = firstNext;
        }
        String proxiesBlock = text.substring(start, stop).trim();
        List<String> names = new ArrayList<>();
        for (String line : proxiesBlock.split("\n")) {
            String t = line.trim();
            if (t.startsWith("-")) {
                String rest = t.substring(1).trim();
                if (rest.startsWith("{")) {
                    int i = rest.indexOf("name:");
                    if (i >= 0) {
                        String v = rest.substring(i + 5).trim();
                        int comma = v.indexOf(',');
                        String name = comma >= 0 ? v.substring(0, comma) : v;
                        names.add(clean(name));
                    }
                } else if (rest.startsWith("name:")) {
                    names.add(clean(rest.substring(5).trim()));
                }
            }
        }
        if (!nodeName.isEmpty() && names.remove(nodeName)) {
            names.add(0, nodeName);
        }
        StringBuilder sb = new StringBuilder();
        sb.append(proxiesBlock).append("\n\n");
        sb.append("proxy-groups:\n");
        sb.append("  - name: SELECT\n");
        sb.append("    type: select\n");
        sb.append("    proxies:\n");
        for (String name : names) {
            sb.append("      - ").append(name).append('\n');
        }
        if (names.isEmpty()) {
            sb.append("      - DIRECT\n");
        }
        sb.append("\nrules:\n  - MATCH,SELECT\n");
        return sb.toString();
    }

    private static int indexOfTopLevel(String text, String key) {
        int idx = 0;
        while (true) {
            int found = text.indexOf(key, idx);
            if (found < 0) {
                return -1;
            }
            boolean lineStart = found == 0 || text.charAt(found - 1) == '\n';
            if (lineStart) {
                return found;
            }
            idx = found + key.length();
        }
    }

    private static String clean(String raw) {
        String value = raw.trim();
        if (value.startsWith("\"") && value.endsWith("\"") && value.length() > 1) {
            value = value.substring(1, value.length() - 1);
        }
        if (value.startsWith("'") && value.endsWith("'") && value.length() > 1) {
            value = value.substring(1, value.length() - 1);
        }
        return value;
    }

    /** 复制内置 geoip 数据，避免 mihomo 启动时联网下载卡住。 */
    private static void ensureGeodata(Context context) {
        File db = new File(context.getFilesDir(), "geoip.metadb");
        long assetSize = -1;
        try (java.io.InputStream probe = context.getAssets().open("geoip.metadb")) {
            assetSize = probe.available();
        } catch (Throwable ignored) {
        }
        if (db.exists() && db.length() > 1024 * 1024
            && (assetSize <= 0 || Math.abs(db.length() - assetSize) < 1024)) {
            return;
        }
        //noinspection ResultOfMethodCallIgnored
        db.delete();
        // 清掉 mihomo 下载的 GeoIP.dat，避免它继续用旧格式
        //noinspection ResultOfMethodCallIgnored
        new File(context.getFilesDir(), "GeoIP.dat").delete();
        try (java.io.InputStream in = context.getAssets().open("geoip.metadb");
             FileOutputStream out = new FileOutputStream(db)) {
            byte[] buffer = new byte[64 * 1024];
            int read;
            while ((read = in.read(buffer)) > 0) {
                out.write(buffer, 0, read);
            }
        } catch (Throwable ignored) {
        }
    }

    public static synchronized boolean start(final Context context, File config) throws Exception {
        ensureGeodata(context);
        if (running()) {
            return true;
        }
        File bin = ensureBinary(context);
        ProcessBuilder builder = new ProcessBuilder(bin.getAbsolutePath(), "-d", context.getFilesDir().getAbsolutePath(), "-f", config.getAbsolutePath());
        builder.redirectErrorStream(true);
        builder.environment().put("HOME", context.getFilesDir().getAbsolutePath());
        process = builder.start();
        final Process current = process;
        LOG.clear();
        new Thread(() -> {
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(current.getInputStream()))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    synchronized (LOG) {
                        LOG.add(line);
                        if (LOG.size() > 200) {
                            LOG.remove(0);
                        }
                    }
                    try {
                        java.io.FileOutputStream logOut = new java.io.FileOutputStream(
                            new File(context.getFilesDir(), "mihomo.log"), true);
                        logOut.write((line + "\n").getBytes("UTF-8"));
                        logOut.close();
                    } catch (Throwable ignored) {
                    }
                }
            } catch (Throwable ignored) {
            }
        }, "mihomo-log").start();
        Thread.sleep(1200);
        return current.isAlive();
    }

    public static synchronized void stop() {
        if (process != null) {
            process.destroy();
            process = null;
        }
    }
}
