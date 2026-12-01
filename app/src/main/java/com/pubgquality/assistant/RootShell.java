package com.pubgquality.assistant;

import android.content.Context;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

/**
 * 命令执行：优先 root（su），没有 root 就退回 Shizuku shell。
 * 另外支持一种「root 桥」：由外部以 root 身份运行的守护脚本轮询应用私有目录，
 * 用于没有 su 管理器但能拿到 root shell 的环境（例如 userdebug 模拟器 adb root）。
 */
public final class RootShell {

    private static final String BRIDGE_CMD = "root_cmd";
    private static final String BRIDGE_OUT = "root_out";
    private static final String BRIDGE_DONE = "root_done";
    private static final String BRIDGE_EXIT = "root_exit";

    private static Boolean rootCache;
    private static Context appContext;

    private RootShell() {
    }

    public static void init(Context context) {
        appContext = context.getApplicationContext();
    }

    private static File bridgeFile(String name) {
        if (appContext == null) {
            return null;
        }
        return new File(appContext.getFilesDir(), name);
    }

    /** 检测 root 桥守护是否存在（由外部脚本创建 root_bridge_ready）。 */
    public static boolean bridgeReady() {
        File marker = bridgeFile("root_bridge_ready");
        return marker != null && marker.exists();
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
        if (bridgeReady()) {
            Shell.Result alive = runViaBridge("echo BRIDGE_OK");
            return alive != null && alive.text().contains("BRIDGE_OK");
        }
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
            if (bridgeReady()) {
                Shell.Result bridged = runViaBridge(command);
                if (bridged != null) {
                    return bridged;
                }
            }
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

    /** 通过 root 桥执行；超时或桥不可用返回 null。 */
    private static Shell.Result runViaBridge(String command) {
        File cmd = bridgeFile(BRIDGE_CMD);
        File out = bridgeFile(BRIDGE_OUT);
        File done = bridgeFile(BRIDGE_DONE);
        File exit = bridgeFile(BRIDGE_EXIT);
        if (cmd == null || out == null || done == null || exit == null) {
            return null;
        }
        try {
            //noinspection ResultOfMethodCallIgnored
            done.delete();
            //noinspection ResultOfMethodCallIgnored
            exit.delete();
            try (FileOutputStream fos = new FileOutputStream(cmd)) {
                fos.write(command.getBytes(StandardCharsets.UTF_8));
            }
            long deadline = System.currentTimeMillis() + 15000;
            while (System.currentTimeMillis() < deadline && !done.exists()) {
                Thread.sleep(60);
            }
            if (!done.exists()) {
                return null;
            }
            String text = out.exists()
                ? new String(Files.readAllBytes(out.toPath()), StandardCharsets.UTF_8) : "";
            int code = 0;
            try {
                code = Integer.parseInt(new String(Files.readAllBytes(exit.toPath())).trim());
            } catch (Throwable ignored) {
            }
            //noinspection ResultOfMethodCallIgnored
            done.delete();
            //noinspection ResultOfMethodCallIgnored
            out.delete();
            //noinspection ResultOfMethodCallIgnored
            exit.delete();
            return new Shell.Result(code, text, "");
        } catch (Throwable t) {
            return null;
        }
    }
}
