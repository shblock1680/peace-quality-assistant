package com.pubgquality.assistant;

import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.color.DynamicColors;

/** 首次进入：选择授权方式（直接访问 / Shizuku / Root）。 */
public class AuthModeActivity extends AppCompatActivity {

    private String selected = "direct";
    private TextView selectedView;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        if (!ThemeUtil.isClassicStyle(this)) {
            DynamicColors.applyToActivityIfAvailable(this);
        }
        setContentView(R.layout.activity_auth_mode);
        StyleKit.apply(this);

        selectedView = findViewById(R.id.authSelected);
        selected = ThemeUtil.authMode(this);
        if (!"shizuku".equals(selected) && !"root".equals(selected) && !"direct".equals(selected)) {
            selected = "direct";
        }
        select(selected, false);

        findViewById(R.id.cardDirect).setOnClickListener(v -> select("direct", true));
        findViewById(R.id.cardShizuku).setOnClickListener(v -> select("shizuku", true));
        findViewById(R.id.cardRoot).setOnClickListener(v -> select("root", true));

        findViewById(R.id.btnAuthConfirm).setOnClickListener(v -> {
            ThemeUtil.setAuthMode(this, selected);
            if ("direct".equals(selected)) {
                requestAllFiles();
            }
            startActivity(new Intent(this, MainActivity.class));
            finish();
        });
    }

    private void select(String mode, boolean updateText) {
        selected = mode;
        int highlight = 0x6622D3EE;
        int normal = 0x00000000;
        findViewById(R.id.cardDirect).setBackgroundColor("direct".equals(mode) ? highlight : normal);
        findViewById(R.id.cardShizuku).setBackgroundColor("shizuku".equals(mode) ? highlight : normal);
        findViewById(R.id.cardRoot).setBackgroundColor("root".equals(mode) ? highlight : normal);
        if (updateText || selectedView != null) {
            String label = "direct".equals(mode) ? "① 直接访问" : "shizuku".equals(mode) ? "② Shizuku 授权" : "③ Root";
            selectedView.setText("当前选择：" + label);
        }
    }

    /** 申请「所有文件访问」权限，用于直接读写 Android/data。 */
    private void requestAllFiles() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return;
        }
        if (!android.os.Environment.isExternalStorageManager()) {
            try {
                Intent intent = new Intent(android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
                intent.setData(Uri.parse("package:" + getPackageName()));
                startActivity(intent);
            } catch (Throwable ignored) {
                try {
                    startActivity(new Intent(android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Throwable ignored2) {
                }
            }
        }
    }
}
