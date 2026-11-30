package com.pubgquality.assistant;

import android.content.Intent;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.color.DynamicColors;

/** 开屏公益广告：3 个画面循环，右上角可跳过。 */
public class SplashActivity extends AppCompatActivity {

    private static final int[][] COLORS = {
        {0xFF1B4D8C, 0xFF0B1B33},   // 反诈 蓝
        {0xFF0E7C6B, 0xFF06251F},   // 节水 绿
        {0xFF7A3E8F, 0xFF2A1333},   // 护眼 紫
    };
    private static final String[] EMOJI = {"🛡️", "💧", "👀"};
    private static final String[] TITLE = {
        "陌生链接不点，验证码不给",
        "关紧水龙头，节约每一滴水",
        "用眼 40 分钟，远眺 5 分钟",
    };
    private static final String[] SUB = {
        "不轻信 · 不转账 · 多核实",
        "地球上只有不到 1% 的淡水可直接使用",
        "保护视力，从今天开始",
    };

    private final Handler handler = new Handler(Looper.getMainLooper());
    private int index;
    private int remain = 6;

    private final Runnable tick = new Runnable() {
        @Override
        public void run() {
            remain--;
            if (remain <= 0) {
                finishSplash();
            } else {
                ((TextView) findViewById(R.id.btnSkipAd)).setText("跳过 " + remain);
                handler.postDelayed(this, 1000);
            }
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_splash);

        if (!shouldShowAds()) {
            finishSplash();
            return;
        }

        findViewById(R.id.btnSkipAd).setOnClickListener(v -> finishSplash());
        render();

        handler.postDelayed(new Runnable() {
            @Override
            public void run() {
                index = (index + 1) % COLORS.length;
                render();
                handler.postDelayed(this, 1800);
            }
        }, 1800);
        handler.postDelayed(tick, 1000);
    }

    private boolean shouldShowAds() {
        return getSharedPreferences("app", MODE_PRIVATE)
            .getBoolean("splash_ads", true);
    }

    private void render() {
        int x = Math.max(0, Math.min(index, COLORS.length - 1));
        findViewById(R.id.splashRoot).setBackground(
            new android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
                new int[]{COLORS[x][0], COLORS[x][1]}));
        ((TextView) findViewById(R.id.splashEmoji)).setText(EMOJI[x]);
        ((TextView) findViewById(R.id.splashTitle)).setText(TITLE[x]);
        ((TextView) findViewById(R.id.splashSub)).setText(SUB[x]);
    }

    private void finishSplash() {
        handler.removeCallbacksAndMessages(null);
        startActivity(new Intent(this, MainActivity.class));
        finish();
    }

    @Override
    protected void onDestroy() {
        super.onDestroy();
        handler.removeCallbacksAndMessages(null);
    }
}
