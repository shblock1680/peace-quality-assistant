package com.pubgquality.assistant;

import android.content.Context;
import android.content.SharedPreferences;

/** 新手引导是否看过的标记。 */
public final class Onboarding {

    private static final String PREFS = "app";
    private static final String KEY_DONE = "onboarding_done";

    private Onboarding() {
    }

    private static SharedPreferences prefs(Context context) {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    public static boolean isDone(Context context) {
        return prefs(context).getBoolean(KEY_DONE, false);
    }

    public static void markDone(Context context) {
        prefs(context).edit().putBoolean(KEY_DONE, true).apply();
    }

    public static void reset(Context context) {
        prefs(context).edit().putBoolean(KEY_DONE, false).apply();
    }
}
