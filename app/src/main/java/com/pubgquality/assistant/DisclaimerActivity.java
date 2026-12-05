package com.pubgquality.assistant;

import android.content.Intent;
import android.os.Bundle;
import android.widget.CheckBox;
import android.widget.ScrollView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.core.widget.NestedScrollView;

import com.google.android.material.color.DynamicColors;

/** 首次启动的免责声明：必须滚动到底部，勾选同意后才能进入。 */
public class DisclaimerActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        setTheme(ThemeUtil.themeRes(this));
        super.onCreate(savedInstanceState);
        if (!ThemeUtil.isClassicStyle(this)) {
            DynamicColors.applyToActivityIfAvailable(this);
        }
        setContentView(R.layout.activity_disclaimer);
        StyleKit.apply(this);

        NestedScrollView scroll = findViewById(R.id.disclaimerScroll);
        CheckBox check = findViewById(R.id.checkAgree);
        android.view.View agree = findViewById(R.id.btnAgree);

        scroll.setOnScrollChangeListener((NestedScrollView.OnScrollChangeListener) (v, x, y, oldX, oldY) -> {
            boolean atBottom = v.getChildAt(0) != null
                && (v.getChildAt(0).getHeight() - v.getHeight() - y) <= 24;
            if (atBottom) {
                check.setEnabled(true);
            }
        });

        scroll.post(() -> {
            android.view.View child = scroll.getChildAt(0);
            if (child != null && child.getHeight() <= scroll.getHeight()) {
                check.setEnabled(true);
            }
        });

        check.setOnCheckedChangeListener((b, checked) -> agree.setEnabled(checked));

        agree.setOnClickListener(v -> {
            ThemeUtil.setDisclaimerAccepted(this, true);
            startActivity(new Intent(this, AuthModeActivity.class));
            finish();
        });

        findViewById(R.id.btnDecline).setOnClickListener(v -> finishAffinity());
    }
}
