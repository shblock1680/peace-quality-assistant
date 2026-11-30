package com.pubgquality.assistant;

import android.content.Context;
import android.content.Intent;
import android.util.Base64;

import org.json.JSONObject;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;

/** Agent 可调用的工具实现。全部走 Shizuku 的 shell 身份，失败时把原因原样返回给模型。 */
public final class AgentTools {

    private static final int MAX_OUTPUT = 4000;
    private static final String PUBG_PKG = "com.tencent.tmgp.pubgmhd";
    private static final String PUBG_CONFIG =
        "/sdcard/Android/data/" + PUBG_PKG
            + "/files/UE4Game/ShadowTrackerExtra/ShadowTrackerExtra/Saved/Config/Android";

    private static final String INJECTION =
        "[FansSwitcher]\n"
            + "+CVars=r.PUBGMaxSupportQualityLevel=4\n"
            + "+CVars=r.PUBGDeviceFPSDef=8\n"
            + "+CVars=r.PUBGDeviceFPSLow=8\n"
            + "+CVars=r.PUBGDeviceFPSMid=8\n"
            + "+CVars=r.PUBGDeviceFPSHigh=8\n"
            + "+CVars=r.PUBGDeviceFPSHDR=8\n"
            + "+CVars=r.PUBGDeviceFPSUltralHigh=8\n"
            + "+CVars=r.PUBGDeviceFPSUltimateHigh=8\n"
            + "+CVars=r.PUBGMSAASupport=4\n"
            + "+CVars=r.PUBGLDR=1";

    private AgentTools() {
    }

    public static String execute(Context context, String name, JSONObject args) {
        try {
            switch (name) {
                case "shell":
                    return shell(args.optString("command"));
                case "read_file":
                    return readFile(args.optString("path"));
                case "write_file":
                    return writeFile(args.optString("path"), args.optString("content"));
                case "list_files":
                    return listFiles(args.optString("path"));
                case "app_action":
                    return appAction(context, args.optString("action"), args.optString("value"));
                default:
                    return "未知工具：" + name;
            }
        } catch (Throwable t) {
            return "工具执行失败：" + t;
        }
    }

    private static String shell(String command) {
        if (command == null || command.trim().isEmpty()) {
            return "错误：command 不能为空";
        }
        if (!Shell.available()) {
            return "错误：Shizuku 未连接，无法执行命令";
        }
        Shell.Result result = RootShell.run(command);
        String text = result.text();
        return truncate("[exit " + result.code + "]\n" + (text.isEmpty() ? "（无输出）" : text));
    }

    private static String readFile(String path) {
        if (path == null || path.isEmpty()) {
            return "错误：path 不能为空";
        }
        if (Shell.available()) {
            Shell.Result result = RootShell.run("cat " + Shell.quote(path) + " 2>&1");
            if (result.code == 0 && !result.out.isEmpty()) {
                return truncate(result.out);
            }
        }
        // 应用自己目录内的文件可以直接读
        try (FileInputStream in = new FileInputStream(path)) {
            byte[] buffer = new byte[8192];
            StringBuilder sb = new StringBuilder();
            int read;
            while ((read = in.read(buffer)) != -1) {
                sb.append(new String(buffer, 0, read, StandardCharsets.UTF_8));
                if (sb.length() > MAX_OUTPUT) {
                    break;
                }
            }
            return truncate(sb.toString());
        } catch (Throwable t) {
            return "读取失败：" + t;
        }
    }

    private static String writeFile(String path, String content) {
        if (path == null || path.isEmpty()) {
            return "错误：path 不能为空";
        }
        if (Shell.available()) {
            String base64 = Base64.encodeToString(
                (content == null ? "" : content).getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
            Shell.Result result = RootShell.run(
                "printf '%s' '" + base64 + "' | base64 -d > " + Shell.quote(path));
            if (result.code == 0) {
                return "已写入 " + path + "（" + (content == null ? 0 : content.length()) + " 字符）";
            }
            Shell.Result chmod = RootShell.run("chmod 644 " + Shell.quote(path) + " 2>/dev/null");
            if (chmod.ok()) {
                return "已写入 " + path;
            }
            return "写入失败：" + result.text();
        }
        try (FileOutputStream out = new FileOutputStream(path)) {
            out.write((content == null ? "" : content).getBytes(StandardCharsets.UTF_8));
            return "已写入 " + path;
        } catch (Throwable t) {
            return "写入失败：" + t;
        }
    }

    private static String listFiles(String path) {
        String target = path == null || path.isEmpty() ? "/sdcard" : path;
        if (!Shell.available()) {
            File dir = new File(target);
            String[] names = dir.list();
            if (names == null) {
                return "读取目录失败：" + target;
            }
            return truncate(String.join("\n", names));
        }
        Shell.Result result = RootShell.run("ls -la " + Shell.quote(target) + " 2>&1");
        return truncate(result.text());
    }

    private static String appAction(Context context, String action, String value) {
        switch (action) {
            case "set_model":
                return AiPrefs.save(context, AiPrefs.url(context), AiPrefs.apiKey(context), value)
                    ? "已把模型切换为 " + value
                    : "保存失败：设备 Keystore 不可用";
            case "set_accent":
                ThemeUtil.setAccent(context, value);
                return "已把主题色切换为 " + value + "（下次打开界面生效）";
            case "set_mode":
                ThemeUtil.setMode(context, value);
                return "已把深浅模式切换为 " + value + "（auto/light/dark）";
            case "apply_injection":
                return applyInjection();
            case "remove_injection":
                return shell("rm -f " + Shell.quote(PUBG_CONFIG + "/EnjoyCJZC.ini"));
            case "export_apk":
                Shell.Result export = RootShell.run(
                    "cp \"$(pm path com.pubgquality.assistant | head -1 | cut -d: -f2)\" "
                        + "\"/sdcard/Download/Peace画质助手.apk\" && chmod 644 \"/sdcard/Download/Peace画质助手.apk\"");
                return export.ok()
                    ? "已导出安装包到 /sdcard/Download/Peace画质助手.apk"
                    : "导出失败：" + export.text();
            case "launch_game":
                try {
                    Intent intent = context.getPackageManager().getLaunchIntentForPackage(PUBG_PKG);
                    if (intent == null) {
                        return "找不到和平精英的启动入口";
                    }
                    intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                    context.startActivity(intent);
                    return "已启动和平精英";
                } catch (Throwable t) {
                    return "启动失败：" + t;
                }
            default:
                return "未知动作：" + action;
        }
    }

    private static String applyInjection() {
        Shell.Result exists = RootShell.run("test -d " + Shell.quote(PUBG_CONFIG) + " && echo OK");
        if (!exists.out.contains("OK")) {
            return "找不到和平精英配置目录，请先启动一次游戏";
        }
        String base64 = Base64.encodeToString(INJECTION.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        Shell.Result written = RootShell.run(
            "printf '%s' '" + base64 + "' | base64 -d > " + Shell.quote(PUBG_CONFIG + "/EnjoyCJZC.ini"));
        RootShell.run("chmod 644 " + Shell.quote(PUBG_CONFIG + "/EnjoyCJZC.ini"));
        return written.ok() ? "已写入一键提升画面配置" : "写入失败：" + written.text();
    }

    private static String truncate(String text) {
        if (text == null) {
            return "";
        }
        return text.length() > MAX_OUTPUT ? text.substring(0, MAX_OUTPUT) + "\n…（输出已截断）" : text;
    }
}
