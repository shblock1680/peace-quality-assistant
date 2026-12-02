package com.pubgquality.assistant;

import android.content.Context;

/**
 * 演示版（包名以 .demo 结尾）专用：跳过免责声明、伪装已获得权限、注入成功演示等，
 * 方便录制宣传视频，不影响正式版行为。
 */
public final class DemoMode {

    private DemoMode() {
    }

    public static boolean isDemo(Context context) {
        return context != null && context.getPackageName().endsWith(".demo");
    }
}
