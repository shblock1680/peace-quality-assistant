package com.pubgquality.assistant;

import android.os.IBinder;
import android.os.ParcelFileDescriptor;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/** 通过 Shizuku 以 shell 身份执行命令的公共入口。 */
public final class Shell {

    private Shell() {
    }

    public static final class Result {
        public final int code;
        public final String out;
        public final String err;

        Result(int code, String out, String err) {
            this.code = code;
            this.out = out;
            this.err = err;
        }

        public boolean ok() {
            return code == 0;
        }

        /** 把 stdout + stderr 合成一段可读文本。 */
        public String text() {
            StringBuilder sb = new StringBuilder();
            if (!out.isEmpty()) {
                sb.append(out);
            }
            if (!err.isEmpty()) {
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                    sb.append('\n');
                }
                sb.append(err);
            }
            return sb.toString();
        }
    }

    public static String quote(String path) {
        return "'" + path.replace("'", "'\\''") + "'";
    }

    public static boolean available() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    public static Result run(String command) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        try {
            IBinder binder = Shizuku.getBinder();
            if (binder == null) {
                return new Result(-1, "", "Shizuku binder 不可用");
            }
            IShizukuService service = IShizukuService.Stub.asInterface(binder);
            IRemoteProcess remote = service.newProcess(new String[] { "sh", "-c", command }, null, null);
            Thread t1 = pump(new ParcelFileDescriptor.AutoCloseInputStream(remote.getInputStream()), out);
            Thread t2 = pump(new ParcelFileDescriptor.AutoCloseInputStream(remote.getErrorStream()), err);
            int code = remote.waitFor();
            t1.join(3000);
            t2.join(3000);
            try {
                remote.destroy();
            } catch (Throwable ignored) {
            }
            return new Result(code, utf8(out), utf8(err));
        } catch (Throwable t) {
            return new Result(-1, utf8(out), String.valueOf(t));
        }
    }

    private static String utf8(ByteArrayOutputStream buffer) {
        return new String(buffer.toByteArray(), StandardCharsets.UTF_8);
    }

    private static Thread pump(InputStream in, ByteArrayOutputStream sink) {
        Thread thread = new Thread(() -> {
            byte[] buf = new byte[8192];
            int read;
            try {
                while ((read = in.read(buf)) != -1) {
                    sink.write(buf, 0, read);
                }
            } catch (Exception ignored) {
            }
        });
        thread.setDaemon(true);
        thread.start();
        return thread;
    }
}
