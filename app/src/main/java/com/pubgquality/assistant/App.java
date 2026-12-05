package com.pubgquality.assistant;

import android.app.Application;

import java.io.File;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/** Writes the last crash to files/crash-last.txt so the next launch can show it. */
public class App extends Application {

    @Override
    public void onCreate() {
        ThemeUtil.init(this);
        super.onCreate();
        SwipePager.register(this);
        RootShell.init(this);
        final Thread.UncaughtExceptionHandler previous = Thread.getDefaultUncaughtExceptionHandler();
        Thread.setDefaultUncaughtExceptionHandler((thread, error) -> {
            try {
                StringWriter buffer = new StringWriter();
                PrintWriter writer = new PrintWriter(buffer);
                writer.println("time=" + new Date());
                writer.println("thread=" + thread.getName());
                error.printStackTrace(writer);
                writer.flush();
                try (FileOutputStream out = new FileOutputStream(new File(getFilesDir(), "crash-last.txt"))) {
                    out.write(buffer.toString().getBytes(StandardCharsets.UTF_8));
                }
            } catch (Throwable ignored) {
            }
            if (previous != null) {
                previous.uncaughtException(thread, error);
            }
        });
        // 启动时把历史明文 Key 迁移成 Keystore 密文（读一次就会触发迁移）
        new Thread(() -> {
            try {
                AiPrefs.apiKey(this);
            } catch (Throwable ignored) {
            }
        }).start();
    }
}
