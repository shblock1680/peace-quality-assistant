package com.pubgquality.assistant;

import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.webkit.CookieManager;
import android.webkit.DownloadListener;
import android.webkit.URLUtil;
import android.webkit.WebChromeClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.TextView;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;

import com.google.android.material.button.MaterialButton;

/** 内置浏览器：首页是图标 + 居中搜索框，进入网页后显示紧凑工具条。 */
public class BrowserActivity extends AppCompatActivity {

    /** 首页搜索用必应（国内可直连，换 google 也行）。 */
    private static final String SEARCH_URL = "https://www.bing.com/search?q=";

    /** 点到这些后缀的链接时直接走下载，避免 WebView 自己把二进制渲染成空白页。 */
    private static final String[] DOWNLOAD_EXT = {
        ".zip", ".apk", ".bin", ".pdf", ".rar", ".7z", ".tar", ".gz", ".tgz",
        ".doc", ".docx", ".xls", ".xlsx", ".ppt", ".pptx", ".mp4", ".mp3", ".exe", ".dmg",
    };

    private WebView webView;
    private EditText searchInput;
    private ProgressBar progress;
    private TextView urlText;
    private View homeView;
    private View webViewContainer;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_browser);
        StyleKit.apply(this);

        GlassNav.attach(this, GlassNav.TAB_BROWSER);
        SwipePager.install(this, GlassNav.TAB_BROWSER);
        webView = findViewById(R.id.webView);
        searchInput = findViewById(R.id.searchInput);
        progress = findViewById(R.id.progress);
        urlText = findViewById(R.id.urlText);
        homeView = findViewById(R.id.homeView);
        webViewContainer = findViewById(R.id.webViewContainer);

        String initialUrl = getIntent() == null ? null : getIntent().getStringExtra("url");

        if (initialUrl != null && !initialUrl.isEmpty()) {
            webView.post(() -> load(initialUrl));
        }
        MaterialButton btnSearch = findViewById(R.id.btnSearch);
        MaterialButton btnBack = findViewById(R.id.btnBack);
        MaterialButton btnHome = findViewById(R.id.btnHome);
        MaterialButton btnDownloads = findViewById(R.id.btnDownloads);
        MaterialButton btnHomeDownloads = findViewById(R.id.btnHomeDownloads);
        MaterialButton btnHomeSettings = findViewById(R.id.btnHomeSettings);

        WebSettings settings = webView.getSettings();
        settings.setJavaScriptEnabled(true);
        settings.setDomStorageEnabled(true);
        settings.setLoadWithOverviewMode(true);
        settings.setUseWideViewPort(true);
        settings.setSupportZoom(true);
        settings.setBuiltInZoomControls(true);
        settings.setDisplayZoomControls(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_COMPATIBILITY_MODE);
        CookieManager.getInstance().setAcceptCookie(true);

        webView.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                Uri uri = request.getUrl();
                String scheme = uri.getScheme() == null ? "" : uri.getScheme();
                if (scheme.startsWith("http")) {
                    if (looksLikeFile(uri)) {
                        download(uri.toString(), view.getSettings().getUserAgentString(), "", "");
                        return true;
                    }
                    return false;
                }
                try {
                    startActivity(new Intent(Intent.ACTION_VIEW, uri));
                } catch (Throwable ignored) {
                }
                return true;
            }

            @Override
            public void onPageFinished(WebView view, String url) {
                urlText.setText(url);
            }
        });

        webView.setWebChromeClient(new WebChromeClient() {
            @Override
            public void onProgressChanged(WebView view, int newProgress) {
                progress.setVisibility(newProgress >= 100 ? View.GONE : View.VISIBLE);
                progress.setProgress(newProgress);
            }
        });

        webView.setDownloadListener(new DownloadListener() {
            @Override
            public void onDownloadStart(String url, String userAgent, String contentDisposition,
                                        String mimeType, long contentLength) {
                download(url, userAgent, contentDisposition, mimeType);
            }
        });

        btnSearch.setOnClickListener(v -> submit());
        searchInput.setOnEditorActionListener((v, actionId, event) -> {
            if (actionId == EditorInfo.IME_ACTION_SEARCH || actionId == EditorInfo.IME_ACTION_GO) {
                submit();
                return true;
            }
            return false;
        });
        btnBack.setOnClickListener(v -> goBack());
        btnHome.setOnClickListener(v -> showHome());
        btnDownloads.setOnClickListener(v -> startActivity(new Intent(this, DownloadsActivity.class)));
        btnHomeDownloads.setOnClickListener(v -> startActivity(new Intent(this, DownloadsActivity.class)));
        btnHomeSettings.setOnClickListener(v -> startActivity(new Intent(this, SettingsActivity.class)));

        showHome();
    }

    private void submit() {
        String text = searchInput.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        searchInput.clearFocus();
        android.view.inputmethod.InputMethodManager imm =
            (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
        if (imm != null) {
            imm.hideSoftInputFromWindow(searchInput.getWindowToken(), 0);
        }
        load(normalize(text));
    }

    /** 有协议就用原样；像域名就补 https；否则当搜索词。 */
    private String normalize(String text) {
        if (text.startsWith("http://") || text.startsWith("https://")) {
            return text;
        }
        boolean looksLikeHost = text.contains(".") && !text.contains(" ") && !text.startsWith(".");
        return looksLikeHost ? "https://" + text : SEARCH_URL + Uri.encode(text);
    }

    private void load(String url) {
        webViewContainer.setVisibility(View.VISIBLE);
        homeView.setVisibility(View.GONE);
        urlText.setText(url);
        webView.loadUrl(url);
    }

    private void showHome() {
        webViewContainer.setVisibility(View.GONE);
        homeView.setVisibility(View.VISIBLE);
        if (webView.getUrl() != null) {
            webView.loadUrl("about:blank");
        }
        searchInput.setText("");
    }

    private void goBack() {
        if (webView.canGoBack()) {
            webView.goBack();
        } else {
            showHome();
        }
    }

    private static boolean looksLikeFile(Uri uri) {
        String path = uri.getPath();
        if (path == null) {
            return false;
        }
        String lower = path.toLowerCase(java.util.Locale.ROOT);
        for (String ext : DOWNLOAD_EXT) {
            if (lower.endsWith(ext)) {
                return true;
            }
        }
        return false;
    }

    private void download(String url, String userAgent, String contentDisposition, String mimeType) {
        if (url.startsWith("data:") || url.startsWith("blob:")) {
            toast("这种链接暂不支持下载");
            return;
        }
        String fileName = URLUtil.guessFileName(url, contentDisposition, mimeType);
        TaskRepo.init(this);
        TaskRepo.Task task = TaskRepo.add(this, url, fileName);
        TaskService.start(this, TaskService.ACTION_START, task.id);
        toast("已加入下载：" + task.name + "\n可在「下载」里查看进度");
    }

    @Override
    public void onBackPressed() {
        if (webViewContainer.getVisibility() == View.VISIBLE) {
            goBack();
            return;
        }
        super.onBackPressed();
    }

    @Override
    protected void onDestroy() {
        if (webView != null) {
            webView.destroy();
        }
        super.onDestroy();
    }

    private void toast(String message) {
        Toast.makeText(this, message, Toast.LENGTH_LONG).show();
    }
}
