package com.pubgquality.assistant;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.slider.Slider;

import android.os.Handler;
import android.os.Looper;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;

/** 设置页：主题色 + 壁纸。 */
public class SettingsActivity extends AppCompatActivity {

    private static final int REQ_PICK = 7001;

    private ChipGroup accentChips;
    private ImageView wallpaperPreview;
    private TextView wallpaperStatus;
    private TextView labelOpacity;
    private ChipGroup modeChips;
    private Slider sliderOpacity;
    private EditText etApiUrl;
    private EditText etApiKey;
    private EditText etModel;
    private TextView modelStatus;
    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_settings);

        GlassNav.attach(this, GlassNav.TAB_SETTINGS);
        SwipePager.install(this, GlassNav.TAB_SETTINGS);
        accentChips = findViewById(R.id.accentChips);
        wallpaperPreview = findViewById(R.id.wallpaperPreview);
        wallpaperStatus = findViewById(R.id.wallpaperStatus);
        labelOpacity = findViewById(R.id.labelOpacity);
        modeChips = findViewById(R.id.modeChips);
        sliderOpacity = findViewById(R.id.sliderOpacity);
        etApiUrl = findViewById(R.id.etApiUrl);
        etApiKey = findViewById(R.id.etApiKey);
        etModel = findViewById(R.id.etModel);
        modelStatus = findViewById(R.id.modelStatus);
        MaterialButton btnPick = findViewById(R.id.btnPickWallpaper);
        MaterialButton btnClear = findViewById(R.id.btnClearWallpaper);
        MaterialButton btnDone = findViewById(R.id.btnDone);

        bindAiFields();
        com.google.android.material.materialswitch.MaterialSwitch splashSwitch =
            findViewById(R.id.switchSplashAds);
        boolean adsEnabled = getSharedPreferences("app", MODE_PRIVATE)
            .getBoolean("splash_ads", true);
        splashSwitch.setChecked(adsEnabled);
        splashSwitch.setOnCheckedChangeListener((button, checked) ->
            getSharedPreferences("app", MODE_PRIVATE)
                .edit().putBoolean("splash_ads", checked).apply());
        View styleCard = findViewById(R.id.btnStyleGlass);
        if (styleCard != null) {
            boolean glass = ThemeUtil.isGlassStyle(this);
            findViewById(R.id.cardAppearance).setVisibility(glass ? View.GONE : View.VISIBLE);
            findViewById(R.id.btnStyleGlass).setOnClickListener(v -> applyStyle("glass"));
            findViewById(R.id.btnStyleAndroid).setOnClickListener(v -> applyStyle("android"));
            findViewById(R.id.btnStyleClassic).setOnClickListener(v -> applyStyle("classic"));
            com.google.android.material.materialswitch.MaterialSwitch fx = findViewById(R.id.switchGlassFx);
            fx.setChecked(ThemeUtil.glassFx(this));
            com.google.android.material.materialswitch.MaterialSwitch refr = findViewById(R.id.switchRefractionAll);
            refr.setChecked(ThemeUtil.refractionAll(this));
            refr.setOnCheckedChangeListener((b, checked) -> {
                ThemeUtil.setRefractionAll(this, checked);
                recreate();
                startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            });
            fx.setOnCheckedChangeListener((b, checked) -> {
                ThemeUtil.setGlassFx(this, checked);
                recreate();
                startActivity(new Intent(this, MainActivity.class)
                    .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
            });
            final android.widget.EditText editSubUrl = findViewById(R.id.editSubUrl);
            final android.widget.TextView subStatus = findViewById(R.id.subStatus);
            final android.widget.TextView nodeStatus = findViewById(R.id.nodeStatus);
            editSubUrl.setText(ThemeUtil.subUrl(this));
            subStatus.setText(ThemeUtil.nodes(this).isEmpty() ? "当前：未导入订阅" : "当前：已导入 " + ThemeUtil.nodes(this).split("\n").length + " 个节点");
            nodeStatus.setText("当前节点：" + describeProxy());
            findViewById(R.id.btnFetchSub).setOnClickListener(v -> {
                String url = editSubUrl.getText().toString().trim();
                if (url.isEmpty() || !url.startsWith("http")) {
                    toast("请填写 http 开头的订阅链接");
                    return;
                }
                ThemeUtil.setSubUrl(this, url);
                toast("正在拉取订阅…");
                new Thread(() -> {
                    try {
                        String text = ProxyConfig.fetch(url);
                        java.util.List<ProxyConfig.Node> nodes = ProxyConfig.parse(text);
                        StringBuilder sb = new StringBuilder();
                        for (ProxyConfig.Node node : nodes) {
                            if (sb.length() > 0) {
                                sb.append('\n');
                            }
                            sb.append(node.serialize());
                        }
                        ThemeUtil.setNodes(this, sb.toString());
                        ThemeUtil.setSubRaw(this, text);
                        runOnUiThread(() -> {
                            subStatus.setText("当前：已导入 " + nodes.size() + " 个节点");
                            toast("订阅解析完成：" + nodes.size() + " 个节点");
                        });
                    } catch (Throwable t) {
                        runOnUiThread(() -> toast("拉取失败：" + t.getMessage()));
                    }
                }, "sub-fetch").start();
            });
            findViewById(R.id.btnPickNode).setOnClickListener(v -> showNodeDialog());
            android.widget.TextView vpnStatus = findViewById(R.id.vpnStatus);
            vpnStatus.setText("VPN：" + (MihomoCore.running() ? "运行中" : "未运行"));
            findViewById(R.id.btnVpnOn).setOnClickListener(v -> {
                if (ThemeUtil.subRaw(this).trim().isEmpty()) {
                    toast("请先拉取订阅，再开启 VPN");
                    return;
                }
                android.content.Intent prepare = android.net.VpnService.prepare(this);
                if (prepare != null) {
                    pendingVpn = true;
                    startActivity(prepare);
                } else {
                    startVpn();
                }
            });
            findViewById(R.id.btnVpnOff).setOnClickListener(v -> {
                android.content.Intent stop = new android.content.Intent(this, MihomoVpnService.class);
                stop.setAction(MihomoVpnService.ACTION_STOP);
                startService(stop);
                vpnStatus.setText("VPN：未运行");
                toast("已关闭 VPN 代理");
            });            findViewById(R.id.btnNotifyPermission).setOnClickListener(v -> {
                if (DownloadNotifier.hasPermission(this)) {
                    toast("通知权限已开启");
                } else {
                    DownloadNotifier.requestPermission(this);
                }
            });
            if (ThemeUtil.isClassicStyle(this)) {
                findViewById(R.id.rowOpacity).setVisibility(View.GONE);
                findViewById(R.id.sliderOpacity).setVisibility(View.GONE);
            }
        }
        findViewById(R.id.btnClearChats).setOnClickListener(v ->
            GlassDialog.confirm(this, "清除聊天记录", "删除所有会话和聊天记录？无法恢复。", "清除", () -> {
                ChatStore.clearAll(this);
                toast("聊天记录已清除");
            }));
        findViewById(R.id.btnReplayTour).setOnClickListener(v -> {
            Onboarding.reset(this);
            startActivity(new android.content.Intent(this, MainActivity.class));
            finish();
        });
        buildAccentChips();
        buildModeChips();
        bindOpacity();
        refreshWallpaper();

        btnPick.setOnClickListener(v -> pickImage());
        btnClear.setOnClickListener(v -> {
            ThemeUtil.setWallpaper(this, false);
            ThemeUtil.wallpaperFile(this).delete();
            refreshWallpaper();
            toast("已移除壁纸");
        });
        btnDone.setOnClickListener(v -> finish());
    }

    private void buildAccentChips() {
        accentChips.removeAllViews();
        String current = ThemeUtil.accent(this);
        for (int i = 0; i < ThemeUtil.ACCENT_KEYS.length; i++) {
            String key = ThemeUtil.ACCENT_KEYS[i];
            Chip chip = new Chip(this);
            chip.setText(ThemeUtil.ACCENT_LABELS[i]);
            chip.setCheckable(true);
            chip.setChecked(key.equals(current));
            chip.setChipBackgroundColor(android.content.res.ColorStateList.valueOf(
                getColor(ThemeUtil.ACCENT_COLORS[i])));
            chip.setTextColor(getColor(key.equals(current) ? R.color.on_accent : R.color.text_primary));
            chip.setTag(key);
            chip.setOnClickListener(v -> {
                ThemeUtil.setAccent(this, key);
                recreate();
            });
            accentChips.addView(chip);
        }
    }

    private void fetchModels() {
        String apiKey = etApiKey.getText().toString().trim();
        if (apiKey.isEmpty()) {
            toast("先填 API Key 再拉取");
            return;
        }
        String modelsUrl = AiApi.modelsUrl(etApiUrl.getText().toString());
        modelStatus.setText("正在拉取…");
        io.execute(() -> {
            try {
                List<String> models = AiApi.fetchModels(modelsUrl, apiKey);
                main.post(() -> {
                    modelStatus.setText("已拉取 " + models.size() + " 个模型，点选即可");
                    showModelPicker(models);
                });
            } catch (Throwable t) {
                String message = t.getMessage() == null ? String.valueOf(t) : t.getMessage();
                main.post(() -> modelStatus.setText("拉取失败：" + message));
            }
        });
    }

    /** 把 …/chat/completions 换成 …/models；只填了域名/v1 也能用。 */




    private void showModelPicker(List<String> models) {
        String[] items = models.toArray(new String[0]);
        String current = etModel.getText().toString().trim();
        int checked = models.indexOf(current);
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(this)
            .setTitle("选择模型（共 " + items.length + " 个）")
            .setSingleChoiceItems(items, checked < 0 ? -1 : checked, (dialog, which) -> {
                etModel.setText(items[which]);
                AiPrefs.save(this,
                    etApiUrl.getText().toString(),
                    etApiKey.getText().toString(),
                    items[which]);
                dialog.dismiss();
                modelStatus.setText("已选择：" + items[which]);
            })
            .setNegativeButton("取消", null)
            .show();
    }
    private void bindAiFields() {
        etApiUrl.setText(AiPrefs.url(this));
        etApiKey.setText(AiPrefs.apiKey(this));
        etModel.setText(AiPrefs.model(this));
        findViewById(R.id.btnSaveAi).setOnClickListener(v -> {
            boolean saved = AiPrefs.save(this,
                etApiUrl.getText().toString(),
                etApiKey.getText().toString(),
                etModel.getText().toString());
            toast(saved ? "AI 配置已保存（Key 已加密）" : "保存失败：设备 Keystore 不可用");
        });
        findViewById(R.id.btnFetchModels).setOnClickListener(v -> fetchModels());
        findViewById(R.id.btnOpenChat).setOnClickListener(v ->
            startActivity(new android.content.Intent(this, ChatActivity.class)));
    }
    private void buildModeChips() {
        modeChips.removeAllViews();
        String current = ThemeUtil.mode(this);
        for (int i = 0; i < ThemeUtil.MODE_KEYS.length; i++) {
            String key = ThemeUtil.MODE_KEYS[i];
            Chip chip = new Chip(this);
            chip.setText(ThemeUtil.MODE_LABELS[i]);
            chip.setCheckable(true);
            chip.setChecked(key.equals(current));
            chip.setOnClickListener(v -> {
                ThemeUtil.setMode(this, key);
                recreate();
            });
            modeChips.addView(chip);
        }
    }

    private void bindOpacity() {
        int percent = ThemeUtil.cardOpacity(this);
        sliderOpacity.setValue(percent);
        labelOpacity.setText(percent + "%");
        sliderOpacity.addOnChangeListener((slider, value, fromUser) -> {
            int v = Math.round(value);
            labelOpacity.setText(v + "%");
            ThemeUtil.setCardOpacity(this, v);
        });
    }
    private void refreshWallpaper() {
        boolean has = ThemeUtil.hasWallpaper(this);
        wallpaperStatus.setText(has ? "当前：已设置壁纸" : "当前：无壁纸（纯色背景）");
        wallpaperPreview.setVisibility(has ? View.VISIBLE : View.GONE);
        if (has) {
            Bitmap bitmap = ThemeUtil.decodeWallpaper(this, 1200);
            wallpaperPreview.setImageBitmap(bitmap);
            GradientDrawable shape = new GradientDrawable();
            shape.setCornerRadius(16f * getResources().getDisplayMetrics().density);
            wallpaperPreview.setBackground(shape);
            wallpaperPreview.setClipToOutline(true);
        }
    }

    private void pickImage() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("image/*");
        try {
            startActivityForResult(intent, REQ_PICK);
        } catch (Throwable first) {
            // 个别机型没有 DocumentsUI，退回普通的取图入口。
            try {
                Intent fallback = new Intent(Intent.ACTION_GET_CONTENT);
                fallback.addCategory(Intent.CATEGORY_OPENABLE);
                fallback.setType("image/*");
                startActivityForResult(fallback, REQ_PICK);
            } catch (Throwable second) {
                toast("打不开图片选择器：" + second.getMessage());
            }
        }
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != REQ_PICK || resultCode != RESULT_OK || data == null || data.getData() == null) {
            return;
        }
        Uri uri = data.getData();
        try (InputStream in = getContentResolver().openInputStream(uri);
             FileOutputStream out = new FileOutputStream(ThemeUtil.wallpaperFile(this))) {
            if (in == null) {
                toast("读不到这张图片");
                return;
            }
            byte[] buffer = new byte[8192];
            int read;
            while ((read = in.read(buffer)) != -1) {
                out.write(buffer, 0, read);
            }
            ThemeUtil.setWallpaper(this, true);
            refreshWallpaper();
            toast("壁纸已设置");
        } catch (Throwable t) {
            File failed = ThemeUtil.wallpaperFile(this);
            if (failed.exists() && failed.length() == 0) {
                //noinspection ResultOfMethodCallIgnored
                failed.delete();
            }
            toast("保存图片失败：" + t.getMessage());
        }
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void applyStyle(String style) {
        ThemeUtil.setStyle(this, style);
        String label = "glass".equals(style) ? "液态玻璃"
            : ("classic".equals(style) ? "经典风格" : "安卓风格");
        toast("已切换为" + label);
        recreate();
        startActivity(new Intent(this, MainActivity.class)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP));
    }

    private boolean pendingVpn;

    @Override
    protected void onResume() {
        super.onResume();
        if (pendingVpn && android.net.VpnService.prepare(this) == null) {
            startVpn();
        }
    }

    private void startVpn() {
        pendingVpn = false;
        android.content.Intent intent = new android.content.Intent(this, MihomoVpnService.class);
        intent.setAction(MihomoVpnService.ACTION_START);
        androidx.core.content.ContextCompat.startForegroundService(this, intent);
        toast("正在启动 mihomo…");
    }

    private String describeProxy() {
        ProxyConfig.Node node = ProxyConfig.Node.parse(ThemeUtil.activeNode(this));
        return node == null ? "未选择（直连）" : node.label();
    }

    private void showNodeDialog() {
        final java.util.List<ProxyConfig.Node> nodes = new java.util.ArrayList<>();
        for (String raw : ThemeUtil.nodes(this).split("\n")) {
            ProxyConfig.Node node = ProxyConfig.Node.parse(raw.trim());
            if (node != null && !node.name.isEmpty()) {
                nodes.add(node);
            }
        }
        if (nodes.isEmpty()) {
            toast("还没有节点，请先拉取订阅");
            return;
        }
        final String[] labels = new String[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            labels[i] = nodes.get(i).label();
        }
        new androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("选择节点（" + nodes.size() + "）")
            .setItems(labels, (dialog, which) -> {
                ProxyConfig.Node node = nodes.get(which);
                ThemeUtil.setActiveNode(this, node.serialize());
                android.widget.TextView nodeStatus = findViewById(R.id.nodeStatus);
                nodeStatus.setText("当前节点：" + node.label());
                toast(node.usable() ? "已启用：" + node.name : "该节点类型需要内核支持，暂不可用");
            })
            .setNegativeButton("取消", null)
            .show();
    }
}
