package com.pubgquality.assistant;

import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.RectF;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.text.InputType;
import android.util.TypedValue;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;
import androidx.core.content.ContextCompat;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import moe.shizuku.server.IRemoteProcess;
import moe.shizuku.server.IShizukuService;
import rikka.shizuku.Shizuku;

/**
 * Peace画质助手：用 Shizuku 的 shell 身份向游戏的 Saved/Config/Android 写入
 * EnjoyCJZC.ini（UE4 会加载该目录下的自定义配置），从而提升画质上限与帧率档位。
 *
 * <p>配置内容与 PUBG Tool 实际写入的 311 字节样本逐字节一致。
 * 和平精英保留 chmod 644；PUBGM 使用与实测样本一致的 chmod 660。</p>
 */
public class MainActivity extends AppCompatActivity {

    private static final int REQ_SHIZUKU = 4901;
    private static final String INJECT_FILE = "EnjoyCJZC.ini";

    /** 与 PUBG Tool 实际写入样本逐字节一致。 */
    private static final String INJECT_CONTENT =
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

    private static final class Game {
        final String pkg;
        final String label;

        Game(String pkg, String label) {
            this.pkg = pkg;
            this.label = label;
        }
    }

    private static final Game[] GAMES = {
        new Game("com.tencent.tmgp.pubgmhd", "和平精英"),
        new Game("com.tencent.ig", "PUBGM 国际"),
        new Game("com.rekoo.pubgm", "PUBGM 台服"),
        new Game("com.pubg.krmobile", "PUBGM 韩服"),
        new Game("com.vng.pubgmobile", "PUBGM 越南"),
        new Game("com.pubg.imobile", "PUBGM 日服"),
    };

    private boolean isPeaceElite() {
        return currentGame != null && "com.tencent.tmgp.pubgmhd".equals(currentGame.pkg);
    }

    private final ExecutorService io = Executors.newSingleThreadExecutor();
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder logBuffer = new StringBuilder();

    private TextView statusText;
    private TextView gameInfo;
    private TextView injectStatus;
    private TextView logText;
    private ChipGroup gameChips;
    private MaterialButton btnPermission;
    private MaterialButton btnApplyUnlock;
    private MaterialButton btnRemove;
    private MaterialButton btnEdit;
    private MaterialButton btnLaunchGame;
    private MaterialButton btnTutorial;
    private MaterialButton btnChat;
    private MaterialButton btnBrowser;
    private MaterialButton btnSettings;
    private View btnColumn;
    private String appliedStyle;
    private volatile boolean rootAvailable;
    private int appliedTheme;
    private NestedScrollView scrollView;
    private View tourOverlay;
    private int tourIndex;

    private Game currentGame;
    private String configDir;
    private int shizukuUid = -1;

    private final Shizuku.OnRequestPermissionResultListener permissionListener =
        (requestCode, grantResult) -> {
            boolean granted = grantResult == PackageManager.PERMISSION_GRANTED;
            log(granted ? "Shizuku 权限已授予" : "Shizuku 权限被拒绝");
            refreshStatus();
        };

    private final Shizuku.OnBinderReceivedListener binderReceived = () -> {
        log("Shizuku 已连接");
        refreshStatus();
    };

    private final Shizuku.OnBinderDeadListener binderDead = () -> {
        log("Shizuku 已断开");
        refreshStatus();
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        appliedTheme = ThemeUtil.themeRes(this);
        setTheme(appliedTheme);
        if (!ThemeUtil.isClassicStyle(this)) {
            DynamicColors.applyToActivityIfAvailable(this);
        }
        super.onCreate(savedInstanceState);
        if (DemoMode.isDemo(this)) {
            ThemeUtil.setDisclaimerAccepted(this, true);
        }
        if (!ThemeUtil.disclaimerAccepted(this)) {
            startActivity(new android.content.Intent(this, DisclaimerActivity.class));
            finish();
            return;
        }
        setContentView(R.layout.activity_main);
        StyleKit.apply(this);
        DownloadNotifier.ensureChannel(this);
        DownloadNotifier.requestPermission(this);
        UpdateChecker.setCurrentActivity(this);
        UpdateChecker.check(this);

        statusText = findViewById(R.id.statusText);
        gameInfo = findViewById(R.id.gameInfo);
        injectStatus = findViewById(R.id.injectStatus);
        logText = findViewById(R.id.logText);
        gameChips = findViewById(R.id.gameChips);
        btnPermission = findViewById(R.id.btnPermission);
        btnApplyUnlock = findViewById(R.id.btnApplyUnlock);
        btnRemove = findViewById(R.id.btnRemove);
        btnEdit = findViewById(R.id.btnEdit);
        btnLaunchGame = findViewById(R.id.btnLaunchGame);
        btnTutorial = findViewById(R.id.btnTutorial);
        findViewById(R.id.githubLink).setOnClickListener(v -> {
            android.content.Intent browser = new android.content.Intent(this, BrowserActivity.class);
            browser.putExtra("url", "https://github.com/shblock1680/peace-quality-assistant");
            startActivity(browser);
        });
        appliedStyle = ThemeUtil.style(this);
        btnColumn = findViewById(R.id.btnColumn);
        btnChat = findViewById(R.id.btnChat);
        btnBrowser = findViewById(R.id.btnBrowser);
        btnSettings = findViewById(R.id.btnSettings);
        boolean glass = ThemeUtil.isGlassStyle(this);
        if (btnColumn != null) {
            btnColumn.setVisibility(glass ? View.GONE : View.VISIBLE);
        }
        android.view.View btnProxyTop = findViewById(R.id.btnProxyTop);
        if (btnProxyTop != null) {
            btnProxyTop.setVisibility(glass ? View.GONE : View.VISIBLE);
            btnProxyTop.setOnClickListener(v -> startActivity(new android.content.Intent(this, ProxyActivity.class)));
        }
        if (btnSettings != null) {
            btnSettings.setVisibility(glass ? View.GONE : View.VISIBLE);
            btnSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));
        }
        if (btnChat != null) {
            btnChat.setOnClickListener(v -> openChat());
        }
        if (btnBrowser != null) {
            btnBrowser.setOnClickListener(v -> startActivity(new Intent(this, BrowserActivity.class)));
        }
        StyleKit.applyMainNavigation(this);
        GlassNav.attach(this, GlassNav.TAB_HOME);
        SwipePager.install(this, GlassNav.TAB_HOME);

        btnPermission.setOnClickListener(v -> requestPermission());
        btnApplyUnlock.setOnClickListener(v -> applyUnlock());
        btnRemove.setOnClickListener(v -> confirmRemove());
        btnEdit.setOnClickListener(v -> openEditor());
        btnLaunchGame.setOnClickListener(v -> launchGame());
        btnTutorial.setOnClickListener(v -> startActivity(new Intent(this, TutorialActivity.class)));

        // 先有视图再注册监听；sticky 回调放到首帧后，避免抢占启动帧
        scrollView = findViewById(R.id.scrollView);
        scrollView.post(() -> {
            Shizuku.addRequestPermissionResultListener(permissionListener);
            Shizuku.addBinderReceivedListenerSticky(binderReceived);
            Shizuku.addBinderDeadListener(binderDead);
        });

        applyWallpaper();
        io.execute(this::showLastCrash);
        if (scrollView != null) {
            scrollView.postDelayed(() -> {
                refreshStatus();
                io.execute(() -> {
                    rootAvailable = RootShell.hasRoot();
                    main.post(this::refreshStatus);
                });
            }, 80);
        }
        maybeShowTour();
    }

    @Override
    protected void onResume() {
        super.onResume();
        UpdateChecker.setCurrentActivity(this);
        if (appliedStyle != null && !appliedStyle.equals(ThemeUtil.style(this))) {
            recreate();
            return;
        }
        if (ThemeUtil.themeRes(this) != appliedTheme) {
            recreate();
            return;
        }
        applyWallpaper();
    }

    /** 壁纸作为最底层背景；卡片透明度按设置里的百分比来，深浅色各自适配蒙版。 */
    private void applyWallpaper() {
        ImageView image = findViewById(R.id.bgImage);
        View scrim = findViewById(R.id.bgScrim);
        boolean has = ThemeUtil.hasWallpaper(this);
        boolean night = ThemeUtil.isNight(this);
        image.setVisibility(has ? View.VISIBLE : View.GONE);
        scrim.setVisibility(has ? View.VISIBLE : View.GONE);
        scrim.setBackgroundColor(night ? 0xB0000000 : 0xB0FFFFFF);
        if (has) {
            try {
                Bitmap bitmap = ThemeUtil.cachedWallpaper(this, 1080);
                if (bitmap != null) {
                    image.setImageBitmap(bitmap);
                }
            } catch (Throwable ignored) {
            }
        }
        int surface = resolveThemeColor(com.google.android.material.R.attr.colorSurface,
            night ? Color.BLACK : Color.WHITE);
        int alpha;
        if (ThemeUtil.isClassicStyle(this)) {
            alpha = 255;
        } else if (!ThemeUtil.isGlassStyle(this)) {
            alpha = Math.round(255f * 0.9f);
        } else {
            alpha = has ? Math.round(255f * ThemeUtil.cardOpacity(this) / 100f) : 255;
        }
        int cardColor = Color.argb(alpha, Color.red(surface), Color.green(surface), Color.blue(surface));
        int[] ids = {R.id.cardShizuku, R.id.cardGame, R.id.cardInject, R.id.cardLog};
        for (int id : ids) {
            View card = findViewById(id);
            if (card instanceof MaterialCardView) {
                ((MaterialCardView) card).setCardBackgroundColor(cardColor);
            } else if (card != null) {
                // 小米/安卓风格：卡片保持完全不透明，忽略「卡片不透明度」设置
                card.setAlpha(ThemeUtil.isGlassStyle(this) ? Math.max(0.3f, alpha / 255f) : 1f);
            }
        }
    }

    private int resolveThemeColor(int attr, int fallback) {
        TypedValue value = new TypedValue();
        if (getTheme().resolveAttribute(attr, value, true)) {
            return value.data;
        }
        return fallback;
    }
    @Override
    protected void onDestroy() {
        super.onDestroy();
        try {
            Shizuku.removeRequestPermissionResultListener(permissionListener);
            Shizuku.removeBinderReceivedListener(binderReceived);
            Shizuku.removeBinderDeadListener(binderDead);
        } catch (Throwable ignored) {
        }
        io.shutdownNow();
    }

    private void showLastCrash() {
        try {
            File file = new File(getFilesDir(), "crash-last.txt");
            if (!file.exists()) {
                return;
            }
            String text = new String(java.nio.file.Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8);
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            log("上次崩溃：\n" + text);
        } catch (Throwable ignored) {
        }
    }

    // ---------------------------------------------------------- 新手引导

    private static final class TourStep {
        final int viewId;
        final String title;
        final String body;

        TourStep(int viewId, String title, String body) {
            this.viewId = viewId;
            this.title = title;
            this.body = body;
        }
    }

    /** 液态玻璃风格：底栏 tab 导航。 */
    private static final TourStep[] TOUR_GLASS = {
        new TourStep(R.id.tabHome, "五栏导航",
            "底部这条玻璃栏有首页、浏览器、AI、设置、代理五格，点哪格去哪页，也可以左右滑动切换。"),
        new TourStep(R.id.btnPermission, "第一步：拿权限",
            "请求 Shizuku 权限（或 root）才能写游戏配置。没有 Shizuku 可以点下面的“查看教程”看视频。"),
        new TourStep(R.id.btnApplyUnlock, "提升画质 / 帧率",
            "一键写入画质与帧率配置；写之前请完全退出游戏。想改参数就用“自定义编辑”。"),
        new TourStep(R.id.tabAi, "AI 助手",
            "配好 API Key 后可以聊天，能切“纯聊天”和“Agent（可读写文件、执行命令）”，支持扫描模型列表。"),
        new TourStep(R.id.tabProxy, "代理 / VPN",
            "粘贴订阅链接或直接扫码导入，选节点时能看到延迟颜色（绿<200ms、蓝<500ms、红更慢），然后开启全局 VPN。"),
        new TourStep(R.id.tabSettings, "设置",
            "界面风格（液态玻璃 / 安卓 / 小米）、主题色、壁纸、AI 接口、下载管理、检查更新都在这里。"),
    };

    /** 安卓 / 小米风格：顶部按钮导航。 */
    private static final TourStep[] TOUR_HEADER = {
        new TourStep(R.id.btnChat, "AI 入口",
            "左上角「AI」是对话入口：配好 API Key 后可以聊天，支持纯聊天 / Agent 两种工作区。"),
        new TourStep(R.id.btnBrowser, "内置浏览器",
            "「浏览器」可以搜索网页、下载文件，主界面的 GitHub 地址也会用它打开。"),
        new TourStep(R.id.btnPermission, "第一步：拿权限",
            "请求 Shizuku 权限（或 root）才能写游戏配置，没有 Shizuku 可以点“查看教程”。"),
        new TourStep(R.id.btnApplyUnlock, "提升画质 / 帧率",
            "一键写入画质与帧率配置，写前请完全退出游戏；“自定义编辑”可以手动改参数。"),
        new TourStep(R.id.btnProxyTop, "代理 / VPN",
            "右上角「代理」进入订阅和节点页：支持扫码导入、延迟颜色，选好节点后开启全局 VPN。"),
        new TourStep(R.id.btnSettings, "设置",
            "「设置」里有界面风格、主题色、壁纸、AI 接口、下载管理、检查更新和重看新手引导。"),
    };

    private static TourStep[] tourStepsFor(android.content.Context context) {
        return ThemeUtil.isGlassStyle(context) ? TOUR_GLASS : TOUR_HEADER;
    }
    private void maybeShowTour() {
        if (Onboarding.isDone(this) || tourOverlay != null) {
            return;
        }
        if (getWindow().getDecorView().getWidth() == 0) {
            getWindow().getDecorView().post(this::maybeShowTour);
            return;
        }
        showTour();
    }

    private void showTour() {
        if (tourOverlay != null) {
            return;
        }
        FrameLayout root = findViewById(android.R.id.content);
        tourOverlay = getLayoutInflater().inflate(R.layout.overlay_tour, root, false);
        root.addView(tourOverlay);
        tourIndex = 0;

        tourOverlay.findViewById(R.id.btnTourSkip).setOnClickListener(v -> finishTour());
        tourOverlay.findViewById(R.id.btnTourPrev).setOnClickListener(v -> {
            if (tourIndex > 0) {
                tourIndex--;
                renderTourStep();
            }
        });
        tourOverlay.findViewById(R.id.btnTourNext).setOnClickListener(v -> {
            if (tourIndex >= tourStepsFor(this).length - 1) {
                finishTour();
            } else {
                tourIndex++;
                renderTourStep();
            }
        });
        renderTourStep();
    }

    private void renderTourStep() {
        if (tourOverlay == null) {
            return;
        }
        TourStep[] steps = tourStepsFor(this);
        TourStep step = steps[tourIndex];
        View target = findViewById(step.viewId);
        if (target != null && scrollView != null) {
            int[] location = new int[2];
            target.getLocationOnScreen(location);
            int margin = dp(160);
            scrollView.smoothScrollTo(0, Math.max(0, scrollView.getScrollY() + location[1] - margin));
        }
        tourOverlay.postDelayed(() -> updateTourUi(step, target), 320);
    }

    private void updateTourUi(TourStep step, View target) {
        if (tourOverlay == null) {
            return;
        }
        TourStep[] steps = tourStepsFor(this);
        ((TextView) tourOverlay.findViewById(R.id.tourStep))
            .setText((tourIndex + 1) + " / " + steps.length);
        ((TextView) tourOverlay.findViewById(R.id.tourTitle)).setText(step.title);
        ((TextView) tourOverlay.findViewById(R.id.tourBody)).setText(step.body);
        ((MaterialButton) tourOverlay.findViewById(R.id.btnTourPrev)).setEnabled(tourIndex > 0);
        ((MaterialButton) tourOverlay.findViewById(R.id.btnTourNext))
            .setText(tourIndex >= steps.length - 1 ? "完成" : "下一步");

        TourHoleView hole = tourOverlay.findViewById(R.id.tourHole);
        View card = tourOverlay.findViewById(R.id.tourCard);
        FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) card.getLayoutParams();
        if (target != null && target.getWidth() > 0) {
            int[] location = new int[2];
            target.getLocationOnScreen(location);
            int pad = dp(6);
            RectF rect = new RectF(
                location[0] - pad,
                location[1] - pad,
                location[0] + target.getWidth() + pad,
                location[1] + target.getHeight() + pad);
            int screenHeight = getResources().getDisplayMetrics().heightPixels;
            params.gravity = rect.centerY() > screenHeight * 0.55f ? Gravity.TOP : Gravity.BOTTOM;
            // 屏幕坐标 → 遮罩控件本地坐标
            int[] holeLocation = new int[2];
            hole.getLocationOnScreen(holeLocation);
            rect.offset(-holeLocation[0], -holeLocation[1]);
            hole.highlight(rect);
        } else {
            hole.highlight(new RectF(0, 0, 0, 0));
            params.gravity = Gravity.BOTTOM;
        }
        card.setLayoutParams(params);
    }

    private void finishTour() {
        Onboarding.markDone(this);
        FrameLayout root = findViewById(android.R.id.content);
        if (tourOverlay != null) {
            root.removeView(tourOverlay);
            tourOverlay = null;
        }
    }

    private int dp(int value) {
        return Math.round(TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP, value, getResources().getDisplayMetrics()));
    }
    // ------------------------------------------------------------- Shizuku

    private boolean shizukuAlive() {
        try {
            return Shizuku.pingBinder();
        } catch (Throwable ignored) {
            return false;
        }
    }

    private void refreshStatus() {
        String auth = ThemeUtil.authMode(this);
        if ("direct".equals(auth) && !DemoMode.isDemo(this)) {
            if (android.os.Environment.isExternalStorageManager()) {
                statusText.setText("直接访问模式 · 已授予「所有文件访问」权限");
            } else {
                statusText.setText("直接访问模式 · 还没授予文件权限，点下面按钮去开启");
            }
            btnPermission.setText("开启文件访问权限");
            btnPermission.setVisibility(View.VISIBLE);
            rootAvailable = false;
            detectGames();
            return;
        }
        if (DemoMode.isDemo(this)) {
            if (statusText != null) {
                statusText.setText("已获得 root 权限 · 可直接注入（Shizuku 可选）");
            }
            if (btnPermission != null) {
                btnPermission.setVisibility(View.GONE);
            }
            rootAvailable = true;
            detectGames();
            return;
        }
        if (rootAvailable) {
            statusText.setText("已获得 root 权限 · 可直接注入（Shizuku 可选）");
            btnPermission.setVisibility(View.GONE);
            detectGames();
            return;
        }
        if (!shizukuAlive()) {
            statusText.setText("Shizuku 未连接。请先安装并启动 Shizuku（Android 11+ 可用无线调试启动）。");
            btnPermission.setVisibility(View.VISIBLE);
            return;
        }
        try {
            shizukuUid = Shizuku.getUid();
        } catch (Throwable ignored) {
            shizukuUid = -1;
        }
        boolean granted;
        try {
            granted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
        } catch (Throwable t) {
            granted = false;
        }
        if (!granted) {
            statusText.setText("已连接 Shizuku，但还没授权。点下面按钮，选「Allow all the time」。");
            btnPermission.setVisibility(View.VISIBLE);
            return;
        }
        String id = shizukuUid == 0 ? "root" : shizukuUid == 2000 ? "shell" : ("uid=" + shizukuUid);
        String mode = rootAvailable ? "root 可用" : ("以 " + id + " 运行");
        statusText.setText("已连接 · " + mode + " · 权限已授予");
        btnPermission.setVisibility(View.GONE);
        detectGames();
    }

    private void requestPermission() {
        if (!shizukuAlive()) {
            toast("Shizuku 没在运行，请先启动 Shizuku");
            refreshStatus();
            return;
        }
        try {
            if (Shizuku.isPreV11()) {
                toast("Shizuku 版本过低（需要 v11+）");
                return;
            }
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                refreshStatus();
                return;
            }
            Shizuku.requestPermission(REQ_SHIZUKU);
        } catch (Throwable t) {
            toast("请求权限失败：" + t);
        }
    }

    // ---------------------------------------------------------------- shell

    // ----------------------------------------------------------- 游戏与目录

    private void detectGames() {
        io.execute(() -> {
            rootAvailable = RootShell.hasRoot();
            List<Game> installed = new ArrayList<>();
            for (Game game : GAMES) {
                Shell.Result r = RootShell.run("pm path " + game.pkg + " 2>/dev/null");
                if (r.code == 0 && r.out.contains("package:")) {
                    installed.add(game);
                }
            }
            main.post(() -> renderGames(installed));
        });
    }

    private void renderGames(List<Game> installed) {
        gameChips.removeAllViews();
        if (DemoMode.isDemo(this) && installed.isEmpty()) {
            // 演示版保留一个明确标注的样例，完整展示与正式版相同的选择控件。
            installed = new ArrayList<>();
            installed.add(new Game(GAMES[0].pkg, "和平精英（演示）"));
        }
        if (installed.isEmpty()) {
            gameInfo.setText("没检测到已安装的 PUBG 系游戏。");
            btnLaunchGame.setVisibility(View.GONE);
            return;
        }
        btnLaunchGame.setVisibility(View.VISIBLE);
        Game first = installed.get(0);
        boolean glass = ThemeUtil.isGlassStyle(this);
        for (Game game : installed) {
            if (glass) {
                GlassButton choice = new GlassButton(this);
                choice.setText((game == first ? "✓ " : "") + game.label);
                choice.setTag(game);
                choice.setSelected(game == first);
                choice.setTextSize(13);
                choice.setMinHeight(dp(40));
                choice.setOnClickListener(v -> {
                    updateGameSelection(gameChips, game);
                    selectGame(game);
                });
                gameChips.addView(choice);
            } else {
                Chip chip = new Chip(this);
                chip.setText(game.label);
                chip.setCheckable(true);
                chip.setChecked(game == first);
                chip.setOnClickListener(v -> selectGame(game));
                StyleKit.styleChip(this, chip);
                gameChips.addView(chip);
            }
        }
        // 底栏挂接早于异步游戏扫描；后添加的 LiquidButton 必须在这里补包装。
        if (glass) {
            RealGlassNav.wrapControls(this, gameChips);
        }
        selectGame(first);
    }

    /** LiquidViews 会添加 OverlayHost，必须在所有后代里找原按钮，不能直接遍历子 View。 */
    private void updateGameSelection(View view, Game selected) {
        Object tag = view.getTag();
        if (view instanceof GlassButton && tag instanceof Game) {
            Game game = (Game) tag;
            boolean checked = game == selected;
            view.setSelected(checked);
            ((GlassButton) view).setText((checked ? "✓ " : "") + game.label);
        }
        if (view instanceof android.view.ViewGroup) {
            android.view.ViewGroup group = (android.view.ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                updateGameSelection(group.getChildAt(i), selected);
            }
        }
    }

    private void selectGame(Game game) {
        currentGame = game;
        if (DemoMode.isDemo(this)) {
            configDir = "/sdcard/Android/data/" + game.pkg
                + "/files/UE4Game/ShadowTrackerExtra/ShadowTrackerExtra/Saved/Config/Android";
            gameInfo.setText(game.label + "（" + game.pkg + "）· 演示配置目录");
            injectStatus.setText("当前：已注入画质上限 4 · 帧率索引 8 · MSAA 4x（演示）");
            return;
        }
        configDir = null;
        injectStatus.setText("—");
        gameInfo.setText("正在查找 " + game.label + " 的配置目录…");
        io.execute(() -> {
            String base = "/sdcard/Android/data/" + game.pkg;
            String[] known = {
                base + "/files/UE4Game/ShadowTrackerExtra/ShadowTrackerExtra/Saved/Config/Android",
                base + "/files/UE4Game/ShadowTrackerExtra/Saved/Config/Android",
            };
            String found = null;
            for (String candidate : known) {
                Shell.Result exists = RootShell.run("test -d " + Shell.quote(candidate) + " && echo OK");
                if (exists.out.contains("OK")) {
                    found = candidate;
                    break;
                }
            }
            if (found == null) {
                Shell.Result find = RootShell.run("find " + Shell.quote(base) + " -type d -path '*Saved/Config/Android' 2>/dev/null | head -1");
                found = firstLine(find.out);
            }
            final String resolved = found;
            main.post(() -> {
                configDir = resolved;
                if (resolved == null) {
                    gameInfo.setText("没找到 Saved/Config/Android。先启动一次游戏再回来。");
                } else {
                    gameInfo.setText("配置目录：" + resolved);
                    refreshInjectStatus();
                }
            });
        });
    }

    private String firstLine(String text) {
        if (text == null) {
            return null;
        }
        for (String line : text.split("\n")) {
            String trimmed = line.trim();
            if (!trimmed.isEmpty()) {
                return trimmed;
            }
        }
        return null;
    }

    private String injectPath() {
        return configDir == null ? null : configDir + "/" + INJECT_FILE;
    }

    private void refreshInjectStatus() {
        final String path = injectPath();
        if (path == null) {
            return;
        }
        io.execute(() -> {
            Shell.Result exists = RootShell.run("test -f " + Shell.quote(path) + " && echo YES");
            if (!exists.out.contains("YES")) {
                if (DemoMode.isDemo(this)) {
                    main.post(() -> injectStatus.setText("当前：已注入画质上限 4 · 帧率索引 8 · MSAA 4x"));
                    return;
                }
                main.post(() -> injectStatus.setText("当前：未注入（游戏使用内置画质档位）"));
                return;
            }
            Shell.Result read = RootShell.run("cat " + Shell.quote(path));
            Shell.Result stat = RootShell.run("ls -l " + Shell.quote(path));
            String text = read.out;
            String quality = "?";
            String fps = "?";
            Matcher mq = Pattern.compile("r\\.PUBGMaxSupportQualityLevel=(\\d+)").matcher(text);
            if (mq.find()) {
                quality = mq.group(1);
            }
            Matcher mf = Pattern.compile("r\\.PUBGDeviceFPSDef=(\\d+)").matcher(text);
            if (mf.find()) {
                fps = mf.group(1);
            }
            String finalQuality = quality;
            String finalFps = fps;
            String[] parts = stat.out.trim().split("\\s+");
            String mode = parts.length > 0 ? parts[0] : "?";
            String owner = parts.length > 2 ? parts[2] : "?";
            String size = parts.length > 4 ? parts[4] : "?";
            String summary = mode + " · " + owner + " · " + size + " 字节";
            main.post(() -> injectStatus.setText(
                "当前：已注入 · 画质上限 " + finalQuality + " · 帧率档 " + finalFps + "\n"
                    + summary + "\n" + path));
        });
    }

    // ------------------------------------------------------------- 操作

    /** 快捷启动当前选中的游戏。 */
    private void launchGame() {
        if (currentGame == null) {
            toast("先选择一个已安装的游戏");
            return;
        }
        try {
            Intent intent = getPackageManager().getLaunchIntentForPackage(currentGame.pkg);
            if (intent == null) {
                toast("找不到启动入口：" + currentGame.pkg);
                return;
            }
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
            startActivity(intent);
            log("已启动 " + currentGame.label);
        } catch (Throwable t) {
            log("启动失败：" + t);
            toast("启动失败：" + t);
        }
    }
    /** 主界面左上角的 AI 入口：没配 Key 就直接跳到设置页去配。 */
    private void openChat() {
        if (!AiPrefs.configured(this)) {
            toast("先配置 AI 接口");
            startActivity(new Intent(this, SettingsActivity.class));
            return;
        }
        startActivity(new Intent(this, ChatActivity.class));
    }
    private void applyUnlock() {
        if (!requireReady()) {
            return;
        }
        if (DemoMode.isDemo(this)) {
            log("检测到游戏配置目录：/sdcard/Android/data/.../files");
            log("写入 EnjoyCJZC.ini（演示）…");
            io.execute(() -> {
                try {
                    Thread.sleep(900);
                } catch (InterruptedException ignored) {
                }
                main.post(() -> {
                    log("已写入 " + INJECT_CONTENT.length() + " 字节（演示）");
                    snackbar("已写入，进游戏看看");
                });
            });
            return;
        }
        GlassDialog.confirm(this, "一键提升画面",
            "写入 " + INJECT_FILE + "：画质上限 4、8 档帧率索引 8、MSAA 4、LDR 开。\n\n"
                + "请先完全退出游戏，写入后再启动游戏。", "写入", () -> io.execute(() -> {
                    boolean ok = writeInjection(INJECT_CONTENT);
                    log(ok ? "已写入提升配置（" + INJECT_CONTENT.length() + " 字节）" : "写入失败");
                    main.post(() -> {
                        refreshInjectStatus();
                        snackbar(ok ? "已写入，进游戏看看" : "写入失败，看日志");
                    });
                }));
    }

    private void confirmRemove() {
        if (!requireReady()) {
            return;
        }
        if (DemoMode.isDemo(this)) {
            log("已删除注入文件（演示）");
            snackbar("已删除");
            return;
        }
        GlassDialog.confirm(this, "删除注入", "删除 " + INJECT_FILE + "，游戏回到它自己的画质设置。", "删除", () -> io.execute(() -> {
            Shell.Result rm = RootShell.run("rm -f " + Shell.quote(injectPath()));
            log((rm.code == 0 ? "已删除注入文件" : "删除失败：" + rm.err.trim()));
            main.post(() -> {
                refreshInjectStatus();
                snackbar(rm.code == 0 ? "已删除" : "删除失败");
            });
        }));
    }

    private void openEditor() {
        if (!requireReady()) {
            return;
        }
        io.execute(() -> {
            Shell.Result read = RootShell.run("cat " + Shell.quote(injectPath()));
            String content = read.code == 0 && !read.out.isEmpty() ? read.out : INJECT_CONTENT;
            main.post(() -> {
                EditText editor = new EditText(this);
                editor.setInputType(InputType.TYPE_CLASS_TEXT
                    | InputType.TYPE_TEXT_FLAG_MULTI_LINE
                    | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
                editor.setTypeface(android.graphics.Typeface.MONOSPACE);
                editor.setTextSize(10);
                editor.setMinLines(14);
                editor.setText(content);
                GlassDialog.input(this, INJECT_FILE, content, "保存", text -> io.execute(() -> {
                    boolean ok = writeInjection(text);
                    log(ok ? "已保存自定义配置" : "保存失败");
                    main.post(() -> {
                        refreshInjectStatus();
                        snackbar(ok ? "已保存" : "保存失败");
                    });
                }));
            });
        });
    }

    /** 直接访问模式：用 MANAGE_EXTERNAL_STORAGE 直接找游戏配置目录。 */
    private String findConfigDirDirect() {
        String base = android.os.Environment.getExternalStorageDirectory().getAbsolutePath();
        for (Game game : GAMES) {
            String root = base + "/Android/data/" + game.pkg + "/files";
            java.io.File files = new java.io.File(root);
            if (!files.isDirectory()) {
                continue;
            }
            String[] candidates = {"UE4Game", "UnrealGame"};
            for (String dir : candidates) {
                java.io.File ue = new java.io.File(files, dir);
                java.io.File[] kids = ue.listFiles();
                if (kids == null) {
                    continue;
                }
                for (java.io.File kid : kids) {
                    String path = kid.getAbsolutePath() + "/Saved/Config/Android";
                    if (new java.io.File(path).isDirectory()) {
                        currentGame = game;
                        return path;
                    }
                }
            }
        }
        return null;
    }

    private void requestAllFilesPermission() {
        if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            return;
        }
        try {
            android.content.Intent intent = new android.content.Intent(
                android.provider.Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION);
            intent.setData(android.net.Uri.parse("package:" + getPackageName()));
            startActivity(intent);
        } catch (Throwable t) {
            try {
                startActivity(new android.content.Intent(
                    android.provider.Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (Throwable ignored) {
            }
        }
    }
    private boolean writeInjection(String content) {
        final boolean peaceElite = isPeaceElite();
        final int permission = peaceElite ? 0644 : 0660;
        final String permissionText = peaceElite ? "644" : "660";
        if ("direct".equals(ThemeUtil.authMode(this)) && !DemoMode.isDemo(this)) {
            String directPath = injectPath();
            if (directPath == null) {
                return false;
            }
            try (java.io.FileOutputStream out = new java.io.FileOutputStream(directPath)) {
                out.write(content.getBytes(java.nio.charset.StandardCharsets.UTF_8));
                out.flush();
                android.system.Os.chmod(directPath, permission);
                log("已直接写入：" + directPath + "，权限 " + permissionText);
                return true;
            } catch (Throwable t) {
                log("直接写入失败：" + t);
                return false;
            }
        }
        String path = injectPath();
        if (path == null) {
            return false;
        }
        String base64 = Base64.encodeToString(content.getBytes(StandardCharsets.UTF_8), Base64.NO_WRAP);
        Shell.Result written = RootShell.run("printf '%s' '" + base64 + "' | base64 -d > " + Shell.quote(path));
        if (written.code != 0) {
            String marker = "PQEOF" + System.currentTimeMillis();
            written = RootShell.run("cat > " + Shell.quote(path) + " <<'" + marker + "'\n" + content + "\n" + marker);
        }
        if (written.code != 0) {
            return false;
        }
        Shell.Result chmod = RootShell.run("chmod " + permissionText + " " + Shell.quote(path));
        if (chmod.code != 0) {
            log("设置文件权限失败：" + chmod.err.trim());
            return false;
        }
        log("写入后权限：" + RootShell.run("ls -l " + Shell.quote(path)).out.trim());
        return true;
    }

    private boolean requireReady() {
        if (DemoMode.isDemo(this)) {
            return true;
        }
        if ("direct".equals(ThemeUtil.authMode(this))) {
            if (!android.os.Environment.isExternalStorageManager()) {
                toast("请先开启「所有文件访问」权限");
                requestAllFilesPermission();
                return false;
            }
            if (configDir == null) {
                configDir = findConfigDirDirect();
            }
            if (configDir == null) {
                toast("没找到游戏配置目录，请先启动一次游戏");
                return false;
            }
            return true;
        }
        if (!shizukuAlive()) {
            toast("Shizuku 未连接");
            return false;
        }
        try {
            if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
                toast("还没授予 Shizuku 权限");
                requestPermission();
                return false;
            }
        } catch (Throwable t) {
            toast("Shizuku 状态异常");
            return false;
        }
        if (configDir == null) {
            toast("还没找到游戏配置目录");
            return false;
        }
        return true;
    }

    // ---------------------------------------------------------------- UI

    private void log(String message) {
        String time = new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date());
        main.post(() -> {
            logBuffer.insert(0, time + "  " + message + "\n");
            if (logBuffer.length() > 20000) {
                logBuffer.setLength(20000);
            }
            if (logText != null) {
                logText.setText(logBuffer.toString());
            }
        });
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_SHORT).show();
    }

    private void snackbar(String message) {
        Snackbar.make(findViewById(android.R.id.content), message, Snackbar.LENGTH_SHORT).show();
    }
}
