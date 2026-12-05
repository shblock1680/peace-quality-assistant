package com.pubgquality.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import java.io.File;

/** 主题色、深浅模式、壁纸与卡片透明度的读写。 */
public final class ThemeUtil {

    public static final String PREFS = "theme";
    public static final String KEY_ACCENT = "accent";
    public static final String KEY_WALLPAPER = "wallpaper";
    public static final String KEY_STYLE = "ui_style";
    public static final String KEY_GLASS_FX = "glass_fx";
    public static final String KEY_REFRACTION_ALL = "refraction_all";
    public static final String KEY_DISCLAIMER = "disclaimer_accepted";
    public static final String KEY_LAST_TAG = "last_seen_tag";
    public static final String KEY_PROXY = "http_proxy";
    public static final String KEY_SUB = "sub_url";
    public static final String KEY_NODES = "sub_nodes";
    public static final String KEY_NODE = "active_node";
    public static final String KEY_SUB_RAW = "sub_raw";
    public static final String KEY_AUTH_MODE = "auth_mode";
    public static final String KEY_TRAFFIC_TOTAL = "traffic_total";
    public static final String KEY_TRAFFIC_USED = "traffic_used";
    public static final String KEY_IP_INFO = "ip_info";
    public static final String KEY_MODE = "appearance_mode";
    public static final String KEY_CARD_OPACITY = "card_opacity";

    /** 外观模式：跟随系统 / 浅色 / 深色。 */
    public static final String[] MODE_KEYS = {"auto", "light", "dark"};
    public static final String[] MODE_LABELS = {"跟随系统", "浅色", "深色"};

    public static final String[] ACCENT_KEYS = {"orange", "blue", "purple", "green", "pink", "red"};
    public static final String[] ACCENT_LABELS = {"琥珀", "海蓝", "紫罗兰", "青翠", "樱粉", "赤红"};
    public static final int[] ACCENT_COLORS = {
        R.color.accent_orange, R.color.accent_blue, R.color.accent_purple,
        R.color.accent_green, R.color.accent_pink, R.color.accent_red,
    };

    private ThemeUtil() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String accent(Context context) {
        return prefs(context).getString(KEY_ACCENT, "orange");
    }

    public static void setAccent(Context context, String key) {
        prefs(context).edit().putString(KEY_ACCENT, key).apply();
    }

    public static String mode(Context context) {
        return prefs(context).getString(KEY_MODE, "auto");
    }

    public static void setMode(Context context, String key) {
        prefs(context).edit().putString(KEY_MODE, key).apply();
    }

    /** 当前是否应该用浅色。auto 时跟随系统。 */
    public static boolean isNight(Context context) {
        
        String mode = mode(context);
        if ("light".equals(mode)) {
            return false;
        }
        if ("dark".equals(mode)) {
            return true;
        }
        int uiMode = context.getResources().getConfiguration().uiMode
            & Configuration.UI_MODE_NIGHT_MASK;
        return uiMode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** 卡片不透明度，40–100（百分比）。 */
    public static int cardOpacity(Context context) {
        return prefs(context).getInt(KEY_CARD_OPACITY, 88);
    }

    public static void setCardOpacity(Context context, int percent) {
        prefs(context).edit().putInt(KEY_CARD_OPACITY, percent).apply();
    }

    public static int themeRes(Context context) {
        boolean light = !isNight(context);
        String accent = accent(context);
        if (light) {
            switch (accent) {
                case "blue":
                    return R.style.Theme_PUBGQuality_Light_Blue;
                case "purple":
                    return R.style.Theme_PUBGQuality_Light_Purple;
                case "green":
                    return R.style.Theme_PUBGQuality_Light_Green;
                case "pink":
                    return R.style.Theme_PUBGQuality_Light_Pink;
                case "red":
                    return R.style.Theme_PUBGQuality_Light_Red;
                default:
                    return R.style.Theme_PUBGQuality_Light;
            }
        }
        switch (accent) {
            case "blue":
                return R.style.Theme_PUBGQuality_Blue;
            case "purple":
                return R.style.Theme_PUBGQuality_Purple;
            case "green":
                return R.style.Theme_PUBGQuality_Green;
            case "pink":
                return R.style.Theme_PUBGQuality_Pink;
            case "red":
                return R.style.Theme_PUBGQuality_Red;
            default:
                return R.style.Theme_PUBGQuality;
        }
    }

    /** 界面风格：glass（液态玻璃）或 classic（小米/Miuix）；android 自动迁移为 classic。 */
    public static String style(Context context) {
        SharedPreferences preferences = prefs(context);
        String value = preferences.getString(KEY_STYLE, "glass");
        if ("android".equals(value)) {
            preferences.edit().putString(KEY_STYLE, "classic").apply();
            return "classic";
        }
        return value;
    }

    public static void setStyle(Context context, String style) {
        prefs(context).edit().putString(KEY_STYLE, style).apply();
    }

    public static boolean isGlassStyle(Context context) {
        return "glass".equals(style(context));
    }

    public static boolean isClassicStyle(Context context) {
        return "classic".equals(style(context));
    }

    /** 液态玻璃折射特效（AGSL）；默认关闭，避免低端设备卡顿。 */
    public static boolean glassFx(Context context) {
        return prefs(context).getBoolean(KEY_GLASS_FX, false);
    }

    public static void setGlassFx(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_GLASS_FX, enabled).apply();
    }

    /** 全组件折射特效（卡片/按钮也带色散与高光）。 */
    public static boolean refractionAll(Context context) {
        return prefs(context).getBoolean(KEY_REFRACTION_ALL, false);
    }

    public static void setRefractionAll(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_REFRACTION_ALL, enabled).apply();
    }

    public static boolean disclaimerAccepted(Context context) {
        return prefs(context).getBoolean(KEY_DISCLAIMER, false);
    }

    public static void setDisclaimerAccepted(Context context, boolean accepted) {
        prefs(context).edit().putBoolean(KEY_DISCLAIMER, accepted).apply();
    }

    public static String lastSeenTag(Context context) {
        return prefs(context).getString(KEY_LAST_TAG, "");
    }

    public static void setLastSeenTag(Context context, String tag) {
        prefs(context).edit().putString(KEY_LAST_TAG, tag).apply();
    }

    /** 应用内 HTTP 代理，如 10.0.2.2:7897；空表示直连。 */
    private static Context appContext;

    public static void init(Context context) {
        appContext = context.getApplicationContext();
    }

    public static String proxy() {
        Context ctx = appContext;
        return ctx == null ? "" : prefs(ctx).getString(KEY_PROXY, "");
    }

    public static String subUrl(Context context) {
        return prefs(context).getString(KEY_SUB, "");
    }

    public static void setSubUrl(Context context, String url) {
        prefs(context).edit().putString(KEY_SUB, url == null ? "" : url.trim()).apply();
    }

    /** 授权方式：direct（直接访问 data）/ shizuku / root。 */
    public static long trafficTotal(Context context) {
        return prefs(context).getLong(KEY_TRAFFIC_TOTAL, 0L);
    }

    public static long trafficUsed(Context context) {
        return prefs(context).getLong(KEY_TRAFFIC_USED, 0L);
    }

    public static void setTraffic(Context context, long total, long used) {
        prefs(context).edit().putLong(KEY_TRAFFIC_TOTAL, total).putLong(KEY_TRAFFIC_USED, used).apply();
    }

    public static String ipInfo(Context context) {
        return prefs(context).getString(KEY_IP_INFO, "");
    }

    public static void setIpInfo(Context context, String info) {
        prefs(context).edit().putString(KEY_IP_INFO, info == null ? "" : info).apply();
    }

    public static String authMode(Context context) {
        return prefs(context).getString(KEY_AUTH_MODE, "shizuku");
    }

    public static void setAuthMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_AUTH_MODE, mode == null ? "shizuku" : mode).apply();
    }

    public static String subRaw(Context context) {
        return prefs(context).getString(KEY_SUB_RAW, "");
    }

    public static void setSubRaw(Context context, String raw) {
        prefs(context).edit().putString(KEY_SUB_RAW, raw == null ? "" : raw).apply();
    }

    public static String nodes(Context context) {
        return prefs(context).getString(KEY_NODES, "");
    }

    public static void setNodes(Context context, String nodes) {
        prefs(context).edit().putString(KEY_NODES, nodes == null ? "" : nodes).apply();
    }

    public static String activeNode() {
        Context ctx = appContext;
        return ctx == null ? "" : prefs(ctx).getString(KEY_NODE, "");
    }

    public static String activeNode(Context context) {
        return prefs(context).getString(KEY_NODE, "");
    }

    public static void setActiveNode(Context context, String node) {
        prefs(context).edit().putString(KEY_NODE, node == null ? "" : node).apply();
    }

    public static String proxy(Context context) {
        return prefs(context).getString(KEY_PROXY, "");
    }

    public static void setProxy(Context context, String value) {
        prefs(context).edit().putString(KEY_PROXY, value == null ? "" : value.trim()).apply();
    }

    public static File wallpaperFile(Context context) {
        return new File(context.getFilesDir(), "bg.jpg");
    }

    public static boolean hasWallpaper(Context context) {
        return prefs(context).getBoolean(KEY_WALLPAPER, false) && wallpaperFile(context).exists();
    }

    public static void setWallpaper(Context context, boolean enabled) {
        prefs(context).edit().putBoolean(KEY_WALLPAPER, enabled).apply();
    }

    /** 按需降采样解码壁纸，避免 4K 图把内存撑爆。 */
    private static Bitmap wallpaperCache;
    private static long wallpaperCacheAt;

    /** 带缓存的壁纸解码：尺寸或修改时间不变就复用，避免每次 onResume 重新解码。 */
    public static Bitmap cachedWallpaper(Context context, int maxSide) {
        File file = wallpaperFile(context);
        if (!file.exists()) {
            return null;
        }
        long stamp = file.lastModified() ^ (long) maxSide << 20;
        if (wallpaperCache != null && !wallpaperCache.isRecycled() && wallpaperCacheAt == stamp) {
            return wallpaperCache;
        }
        Bitmap bitmap = decodeWallpaper(context, maxSide);
        if (bitmap != null) {
            wallpaperCache = bitmap;
            wallpaperCacheAt = stamp;
        }
        return bitmap;
    }
    public static Bitmap decodeWallpaper(Context context, int maxSide) {
        String path = wallpaperFile(context).getAbsolutePath();
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(path, bounds);
        int sample = 1;
        if (bounds.outWidth > 0 && bounds.outHeight > 0) {
            int longest = Math.max(bounds.outWidth, bounds.outHeight);
            while (longest / (sample * 2) >= maxSide) {
                sample *= 2;
            }
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sample;
        return BitmapFactory.decodeFile(path, options);
    }
}
