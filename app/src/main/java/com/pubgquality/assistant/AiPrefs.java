package com.pubgquality.assistant;

import android.content.Context;
import android.content.SharedPreferences;

/** AI 接口配置：地址、Key（Keystore 加密存储）、模型。 */
public final class AiPrefs {

    public static final String PREFS = "ai";
    public static final String KEY_URL = "base_url";
    public static final String KEY_KEY = "api_key";
    public static final String KEY_KEY_ENC = "api_key_enc";
    public static final String KEY_MODEL = "model";
    public static final String KEY_CHAT_MODE = "chat_mode";

    public static final String DEFAULT_URL = "https://api.deepseek.com/v1/chat/completions";
    public static final String DEFAULT_MODEL = "deepseek-chat";

    private AiPrefs() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static String url(Context context) {
        return prefs(context).getString(KEY_URL, DEFAULT_URL);
    }

    /** 读取 Key：自动把历史版本留下的明文迁移成密文。 */
    public static String apiKey(Context context) {
        SharedPreferences prefs = prefs(context);
        String legacy = prefs.getString(KEY_KEY, null);
        if (legacy != null && !legacy.isEmpty()) {
            String encrypted = SecretStore.encrypt(context, legacy);
            if (encrypted != null) {
                prefs.edit()
                    .putString(KEY_KEY_ENC, encrypted)
                    .remove(KEY_KEY)
                    .apply();
            }
            return legacy;
        }
        return SecretStore.decrypt(context, prefs.getString(KEY_KEY_ENC, ""));
    }

    public static String model(Context context) {
        return prefs(context).getString(KEY_MODEL, DEFAULT_MODEL);
    }

    /**
     * 保存配置。Key 加密失败（设备 Keystore 异常）时返回 false，绝不退回明文存储。
     */
    public static boolean save(Context context, String url, String apiKey, String model) {
        String key = apiKey == null ? "" : apiKey.trim();
        String encrypted = SecretStore.encrypt(context, key);
        if (encrypted == null) {
            return false;
        }
        prefs(context).edit()
            .putString(KEY_URL, url.trim())
            .putString(KEY_KEY_ENC, encrypted)
            .putString(KEY_MODEL, model.trim())
            .remove(KEY_KEY)
            .apply();
        return true;
    }

    public static boolean configured(Context context) {
        return !apiKey(context).isEmpty() && !url(context).isEmpty();
    }

    /** 聊天工作区：chat（纯聊天）或 agent（可调工具）。 */
    public static String mode(Context context) {
        return prefs(context).getString(KEY_CHAT_MODE, "chat");
    }

    public static void setMode(Context context, String mode) {
        prefs(context).edit().putString(KEY_CHAT_MODE, mode).apply();
    }

    /** 导出配置时用：Key 打码，避免日志/截图泄露。 */
    public static String maskedKey(Context context) {
        String key = apiKey(context);
        if (key.length() <= 8) {
            return "****";
        }
        return key.substring(0, 4) + "****" + key.substring(key.length() - 4);
    }
}
