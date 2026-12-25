package org.telegram.ui.xenogram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;

public final class XenogramConfig {

    private static final String PREFS_NAME = "xenogram_prefs";
    private static final String KEY_HEADER_TITLE = "header_title";
    private static final String KEY_HIDE_STORIES = "hide_stories";
    public static final String DEFAULT_HEADER_TITLE = "Xenogram";

    private XenogramConfig() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getHeaderTitle() {
        try {
            String value = prefs().getString(KEY_HEADER_TITLE, DEFAULT_HEADER_TITLE);
            if (value == null || TextUtils.isEmpty(value.trim())) {
                return DEFAULT_HEADER_TITLE;
            }
            return value.trim();
        } catch (Exception ignore) {
            return DEFAULT_HEADER_TITLE;
        }
    }

    public static void setHeaderTitle(String title) {
        String clean = title == null ? "" : title.trim();
        if (clean.isEmpty()) {
            clean = DEFAULT_HEADER_TITLE;
        }
        prefs().edit().putString(KEY_HEADER_TITLE, clean).apply();
    }

    public static boolean isHideStories() {
        try {
            return prefs().getBoolean(KEY_HIDE_STORIES, false);
        } catch (Exception ignore) {
            return false;
        }
    }

    public static void setHideStories(boolean hide) {
        prefs().edit().putBoolean(KEY_HIDE_STORIES, hide).apply();
    }
}
