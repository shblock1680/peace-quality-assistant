package com.pubgquality.assistant;

import java.io.BufferedReader;
import java.io.InputStreamReader;

/** 命令执行：优先 root（su），没有 root 就退回 Shizuku shell。 */
public final class RootShell {

    private static Boolean rootCache;

    private RootShell() {
    }

    /** 检测 su 是否可用（带 2 秒超时，避免卡在授权弹窗）。 */
    public static synchronized boolean hasRoot() {
        if (rootCache != null) {
            return rootCache;
        }
        rootCache = probe();
        return rootCache;
    }

    private static boolean probe() {
        Process process = null;
        try {
            process = new ProcessBuilder("su", "-c", "echo ROOT_OK").redirectErrorStream(true).start();
            final Process finalProcess = process;
            Thread killer = new Thread(() -> {
                try {
                    Thread.sleep(2000);
                    finalProcess.destroy();
                } catch (Throwable ignored) {
                }
            });
            killer.setDaemon(true);
            killer.start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("ROOT_OK")) {
                    return true;
                }
            }
            return process.waitFor() == 0;
        } catch (Throwable t) {
            return false;
        } finally {
            if (process != null) {
                process.destroy();
            }
        }
    }

    /** 执行一条命令，root 不可用时走 Shizuku。 */
    public static Shell.Result run(String command) {
        if (hasRoot()) {
            try {
                Process process = new ProcessBuilder("su", "-c", command).redirectErrorStream(true).start();
                StringBuilder out = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        out.append(line).append('\n');
                    }
                }
                int code = process.waitFor();
                return new Shell.Result(code, out.toString(), "");
            } catch (Throwable t) {
                // 落到 Shizuku
            }
        }
        return Shell.run(command);
    }
}