package com.pubgquality.assistant;

import android.content.Intent;
import android.net.VpnService;
import android.os.Bundle;
import android.widget.EditText;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;

import com.google.android.material.color.DynamicColors;

/** 代理页：订阅解析、节点选择、全局 VPN 开关。 */
public class ProxyActivity extends AppCompatActivity {

    private boolean pendingVpn;
    private androidx.activity.result.ActivityResultLauncher<com.journeyapps.barcodescanner.ScanOptions> scanLauncher;
    private androidx.activity.result.ActivityResultLauncher<Intent> vpnLauncher;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        if (!ThemeUtil.isClassicStyle(this)) {
            DynamicColors.applyToActivityIfAvailable(this);
        }
        setContentView(R.layout.activity_proxy);
        StyleKit.apply(this);
        vpnLauncher = registerForActivityResult(
            new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(),
            result -> {
                // FlClash 的做法：不依赖 resultCode，授权后直接检查 prepare 结果
                if (VpnService.prepare(getApplicationContext()) == null) {
                    startVpn();
                } else {
                    pendingVpn = false;
                    toast("已取消 VPN 授权");
                }
            });        scanLauncher = registerForActivityResult(new com.journeyapps.barcodescanner.ScanContract(), result -> {
            if (result == null || result.getContents() == null) {
                return;
            }
            String url = result.getContents().trim();
            if (!url.startsWith("http")) {
                toast("二维码里不是订阅链接");
                return;
            }
            android.widget.EditText edit = findViewById(R.id.editSubUrl);
            android.widget.TextView status = findViewById(R.id.subStatus);
            edit.setText(url);
            fetchSubscription(url, edit, status);
        });        GlassNav.attach(this, GlassNav.TAB_PROXY);
        SwipePager.install(this, GlassNav.TAB_PROXY);

        final EditText editSubUrl = findViewById(R.id.editSubUrl);
        final TextView subStatus = findViewById(R.id.subStatus);
        final TextView nodeStatus = findViewById(R.id.nodeStatus);
        final TextView vpnStatus = findViewById(R.id.vpnStatus);

        editSubUrl.setText(ThemeUtil.subUrl(this));
        updateSub(subStatus);
        nodeStatus.setText("当前节点：" + describeProxy());
        vpnStatus.setText("VPN：" + (MihomoCore.running() ? "运行中" : "未运行"));

        findViewById(R.id.btnFetchSub).setOnClickListener(v -> {
            String url = editSubUrl.getText().toString().trim();
            if (url.isEmpty() || !url.startsWith("http")) {
                toast("请填写 http 开头的订阅链接");
                return;
            }
            fetchSubscription(url, editSubUrl, subStatus);
        });
        findViewById(R.id.btnScanSub).setOnClickListener(v -> {
            com.journeyapps.barcodescanner.ScanOptions options = new com.journeyapps.barcodescanner.ScanOptions();
            options.setDesiredBarcodeFormats(com.journeyapps.barcodescanner.ScanOptions.QR_CODE);
            options.setPrompt("扫描订阅二维码");
            options.setBeepEnabled(false);
            options.setOrientationLocked(false);
            scanLauncher.launch(options);
        });

        findViewById(R.id.btnCheckIp).setOnClickListener(v -> checkIp());
        updateTraffic();
        updateIpLabel();
        if (MihomoCore.running() && ThemeUtil.ipInfo(this).isEmpty()) {
            findViewById(R.id.btnCheckIp).postDelayed(this::checkIp, 1200);
        }        findViewById(R.id.btnPickNode).setOnClickListener(v -> showNodeDialog(nodeStatus));
        findViewById(R.id.btnVpnOn).setOnClickListener(v -> {
            if (ThemeUtil.subRaw(this).trim().isEmpty()) {
                toast("请先拉取订阅，再开启 VPN");
                return;
            }
            Intent prepare = VpnService.prepare(getApplicationContext());
            if (prepare != null) {
                pendingVpn = true;
                vpnLauncher.launch(prepare);
            } else {
                startVpn();
            }
        });
        findViewById(R.id.btnVpnOff).setOnClickListener(v -> {
            Intent stop = new Intent(this, MihomoVpnService.class);
            stop.setAction(MihomoVpnService.ACTION_STOP);
            startService(stop);
            vpnStatus.setText("VPN：未运行");
            toast("已关闭 VPN 代理");
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        TextView vpnStatus = findViewById(R.id.vpnStatus);
        if (vpnStatus != null) {
            vpnStatus.setText("VPN：" + (MihomoCore.running() ? "运行中" : "未运行"));
        }
        if (pendingVpn && VpnService.prepare(this) == null) {
            startVpn();
        }
    }

    private void updateSub(TextView subStatus) {
        String nodes = ThemeUtil.nodes(this);
        subStatus.setText(nodes.isEmpty() ? "当前：未导入订阅"
            : "当前：已导入 " + nodes.split("\n").length + " 个节点");
    }

    private void startVpn() {
        pendingVpn = false;
        Intent intent = new Intent(this, MihomoVpnService.class);
        intent.setAction(MihomoVpnService.ACTION_START);
        androidx.core.content.ContextCompat.startForegroundService(this, intent);
        toast("正在启动 mihomo…");
    }

    private String describeProxy() {
        ProxyConfig.Node node = ProxyConfig.Node.parse(ThemeUtil.activeNode(this));
        return node == null ? "未选择（直连）" : node.label();
    }

    private void showNodeDialog(TextView nodeStatus) {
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
        toast("正在测速…");
        new Thread(() -> {
            final int[] delays = new int[nodes.size()];
            java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(16);
            java.util.List<java.util.concurrent.Future<?>> futures = new java.util.ArrayList<>();
            for (int i = 0; i < nodes.size(); i++) {
                final int index = i;
                futures.add(pool.submit(() -> {
                    delays[index] = ping(nodes.get(index));
                }));
            }
            for (java.util.concurrent.Future<?> future : futures) {
                try {
                    future.get();
                } catch (Throwable ignored) {
                }
            }
            pool.shutdownNow();
            runOnUiThread(() -> presentNodes(nodes, delays, nodeStatus));
        }, "node-ping").start();
    }

    /** TCP 握手耗时（毫秒），失败返回 -1。 */
    private int ping(ProxyConfig.Node node) {
        try (java.net.Socket socket = new java.net.Socket()) {
            long start = System.nanoTime();
            socket.connect(new java.net.InetSocketAddress(node.server, node.port), 1500);
            return (int) ((System.nanoTime() - start) / 1_000_000L);
        } catch (Throwable t) {
            return -1;
        }
    }

    private CharSequence latencyLabel(ProxyConfig.Node node, int delay) {
        String head = node.name + "  ·  " + node.type + "  ·  ";
        String tail = delay < 0 ? "超时" : delay + " ms";
        int color;
        if (delay < 0) {
            color = 0xFFFF3B30;
        } else if (delay < 200) {
            color = 0xFF34C759;
        } else if (delay < 500) {
            color = 0xFF0A84FF;
        } else {
            color = 0xFFFF3B30;
        }
        android.text.SpannableString span = new android.text.SpannableString(head + tail);
        span.setSpan(new android.text.style.ForegroundColorSpan(color), head.length(), span.length(),
            android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return span;
    }

    private void presentNodes(final java.util.List<ProxyConfig.Node> nodes, final int[] delays,
                              final TextView nodeStatus) {
        final CharSequence[] labels = new CharSequence[nodes.size()];
        for (int i = 0; i < nodes.size(); i++) {
            labels[i] = latencyLabel(nodes.get(i), delays[i]);
        }
        GlassDialog.list(this, "选择节点（" + nodes.size() + "）", labels, -1, true, null, null, which -> {
            ProxyConfig.Node node = nodes.get(which);
            ThemeUtil.setActiveNode(this, node.serialize());
            nodeStatus.setText("当前节点：" + node.name + "  ·  "
                + (delays[which] < 0 ? "超时" : delays[which] + " ms"));
            toast("已选择：" + node.name);
        });
    }
    private void fetchSubscription(String url, android.widget.EditText editSubUrl, TextView subStatus) {
        ThemeUtil.setSubUrl(this, url);
        toast("正在拉取订阅…");
        new Thread(() -> {
            try {
                String text = ProxyConfig.fetch(url, ProxyActivity.this);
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
                    updateSub(subStatus);
                    toast("订阅解析完成：" + nodes.size() + " 个节点");
                });
            } catch (Throwable t) {
                runOnUiThread(() -> {
                    toast("拉取失败：" + t.getMessage());
                    android.widget.TextView status = findViewById(R.id.subStatus);
                    status.setText("拉取失败：" + t.getMessage());
                });
            }
        }, "sub-fetch").start();
    }

    private void updateTraffic() {
        long total = ThemeUtil.trafficTotal(this);
        long used = ThemeUtil.trafficUsed(this);
        android.widget.TextView text = findViewById(R.id.trafficText);
        android.view.View usedBar = findViewById(R.id.usedBar);
        android.view.View freeBar = findViewById(R.id.freeBar);
        if (total <= 0) {
            text.setText("剩余流量：订阅未提供用量信息");
            setBar(usedBar, freeBar, 0, 100);
            return;
        }
        long remain = Math.max(0L, total - used);
        int usedPercent = (int) Math.min(100, Math.round(used * 100.0 / total));
        text.setText("剩余流量：" + formatBytes(remain) + " / " + formatBytes(total)
            + "（已用 " + usedPercent + "%）");
        setBar(usedBar, freeBar, usedPercent, 100 - usedPercent);
    }

    private void setBar(android.view.View usedBar, android.view.View freeBar, int usedWeight, int freeWeight) {
        android.widget.LinearLayout.LayoutParams usedLp =
            (android.widget.LinearLayout.LayoutParams) usedBar.getLayoutParams();
        usedLp.weight = Math.max(0, usedWeight);
        usedBar.setLayoutParams(usedLp);
        android.widget.LinearLayout.LayoutParams freeLp =
            (android.widget.LinearLayout.LayoutParams) freeBar.getLayoutParams();
        freeLp.weight = Math.max(0, freeWeight);
        freeBar.setLayoutParams(freeLp);
    }

    private String formatBytes(long bytes) {
        if (bytes >= 1024L * 1024 * 1024) {
            return String.format(java.util.Locale.US, "%.2f GB", bytes / 1024.0 / 1024 / 1024);
        }
        if (bytes >= 1024L * 1024) {
            return String.format(java.util.Locale.US, "%.1f MB", bytes / 1024.0 / 1024);
        }
        return Math.max(0, bytes / 1024) + " KB";
    }

    private void updateIpLabel() {
        android.widget.TextView ipText = findViewById(R.id.ipText);
        String cached = ThemeUtil.ipInfo(this);
        ipText.setText(cached.isEmpty() ? "出口 IP：未检测" : cached);
    }

    /** 通过 mihomo 的 7890 端口查询出口 IP 的国家。 */
    private void checkIp() {
        final android.widget.TextView ipText = findViewById(R.id.ipText);
        ipText.setText("出口 IP：检测中…");
        new Thread(() -> {
            String result;
            try {
                boolean proxied = MihomoCore.running();
                java.net.Proxy proxy = proxied
                    ? new java.net.Proxy(java.net.Proxy.Type.SOCKS, new java.net.InetSocketAddress("127.0.0.1", 7890))
                    : java.net.Proxy.NO_PROXY;
                java.net.URL url = new java.net.URL("http://ip-api.com/json/?fields=status,country,countryCode,query");
                java.net.HttpURLConnection conn = (java.net.HttpURLConnection) url.openConnection(proxy);
                conn.setConnectTimeout(6000);
                conn.setReadTimeout(6000);
                conn.setRequestProperty("User-Agent", "PeaceAssistant");
                StringBuilder sb = new StringBuilder();
                try (java.io.BufferedReader reader = new java.io.BufferedReader(
                    new java.io.InputStreamReader(conn.getInputStream(), "UTF-8"))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        sb.append(line);
                    }
                }
                conn.disconnect();
                org.json.JSONObject json = new org.json.JSONObject(sb.toString());
                String ip = json.optString("query", "");
                String country = json.optString("country", "");
                if (ip.isEmpty()) {
                    result = "出口 IP：检测失败";
                } else {
                    result = (proxied ? "出口 IP：" : "本机 IP（未开代理）：") + ip
                        + (country.isEmpty() ? "" : "（" + country + "）");
                }
            } catch (Throwable t) {
                result = "出口 IP：检测失败（" + t.getClass().getSimpleName() + "）";
            }
            final String value = result;
            runOnUiThread(() -> {
                ipText.setText(value);
                ThemeUtil.setIpInfo(this, value);
            });
        }, "ip-check").start();
    }
    private void toast(String text) {
        android.widget.Toast.makeText(this, text, android.widget.Toast.LENGTH_SHORT).show();
    }
}
