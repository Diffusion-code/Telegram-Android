package org.telegram.ui.xenogram;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.ApplicationLoader;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public final class XenogramConfig {

    private static final String PREFS_NAME = "xenogram_config";
    private static final String KEY_COMPACT_BUBBLES = "compact_bubbles";
    private static final String KEY_SHOW_SECONDS = "show_seconds";
    private static final String KEY_BUBBLE_RADIUS_DP = "bubble_radius_dp";
    private static final String KEY_FONT_SCALE_PCT = "font_scale_pct";
    private static final String KEY_GLASS_PANELS = "glass_panels";
    private static final String KEY_SHOW_FPS = "show_fps";
    private static final String KEY_LOCAL_MESSAGES = "local_messages_json";
    private static final String KEY_SEEDED = "local_messages_seeded";
    private static final String KEY_NEXT_ID = "local_next_id";

    public static final String MOD_NAME = "Xenogram";
    public static final String ELEMENT_NUMBER = "54";
    public static final String ELEMENT_SYMBOL = "Xe";
    public static final String ELEMENT_LABEL = "XENON";
    public static final String MOD_VERSION = "0.1-sandbox";

    public static final class LocalMessage {
        public long id;
        public String text;
        public long timestampMs;
        public boolean pinned;
        public boolean edited;

        public LocalMessage(long id, String text, long timestampMs, boolean pinned, boolean edited) {
            this.id = id;
            this.text = text;
            this.timestampMs = timestampMs;
            this.pinned = pinned;
            this.edited = edited;
        }
    }

    private XenogramConfig() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isCompactBubbles() {
        return prefs().getBoolean(KEY_COMPACT_BUBBLES, false);
    }

    public static void setCompactBubbles(boolean value) {
        prefs().edit().putBoolean(KEY_COMPACT_BUBBLES, value).apply();
    }

    public static boolean isShowSeconds() {
        return prefs().getBoolean(KEY_SHOW_SECONDS, true);
    }

    public static void setShowSeconds(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_SECONDS, value).apply();
    }

    public static int getBubbleRadiusDp() {
        return Math.max(8, Math.min(24, prefs().getInt(KEY_BUBBLE_RADIUS_DP, 16)));
    }

    public static void setBubbleRadiusDp(int dp) {
        prefs().edit().putInt(KEY_BUBBLE_RADIUS_DP, Math.max(8, Math.min(24, dp))).apply();
    }

    public static int getFontScalePercent() {
        return Math.max(85, Math.min(125, prefs().getInt(KEY_FONT_SCALE_PCT, 100)));
    }

    public static void setFontScalePercent(int pct) {
        prefs().edit().putInt(KEY_FONT_SCALE_PCT, Math.max(85, Math.min(125, pct))).apply();
    }

    public static boolean isGlassPanels() {
        return prefs().getBoolean(KEY_GLASS_PANELS, true);
    }

    public static void setGlassPanels(boolean value) {
        prefs().edit().putBoolean(KEY_GLASS_PANELS, value).apply();
    }

    public static boolean isShowFps() {
        return prefs().getBoolean(KEY_SHOW_FPS, true);
    }

    public static void setShowFps(boolean value) {
        prefs().edit().putBoolean(KEY_SHOW_FPS, value).apply();
    }

    public static synchronized List<LocalMessage> loadLocalMessages() {
        SharedPreferences p = prefs();
        if (!p.getBoolean(KEY_SEEDED, false)) {
            seedDefaultsLocked(p);
        }
        String raw = p.getString(KEY_LOCAL_MESSAGES, "[]");
        ArrayList<LocalMessage> out = new ArrayList<>();
        try {
            JSONArray arr = new JSONArray(raw);
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.optJSONObject(i);
                if (o == null) {
                    continue;
                }
                long id = o.optLong("id", i + 1);
                String text = o.optString("text", "");
                long ts = o.optLong("ts", System.currentTimeMillis());
                boolean pinned = o.optBoolean("pinned", false);
                boolean edited = o.optBoolean("edited", false);
                out.add(new LocalMessage(id, text, ts, pinned, edited));
            }
        } catch (Exception ignore) {
            return Collections.emptyList();
        }
        return out;
    }

    private static void seedDefaultsLocked(SharedPreferences p) {
        long now = System.currentTimeMillis();
        ArrayList<LocalMessage> defaults = new ArrayList<>();
        defaults.add(new LocalMessage(
                1,
                "Xenogram (Xe 54) запущен в локальном режиме.\nАккаунт и api_id / api_hash пока не нужны.",
                now - 120_000L,
                true,
                false
        ));
        defaults.add(new LocalMessage(
                2,
                "Это локальное Избранное: сообщения сохраняются на телефоне. Удерживай сообщение, чтобы скопировать, изменить, закрепить или удалить.",
                now - 60_000L,
                false,
                false
        ));
        defaults.add(new LocalMessage(
                3,
                "Нажми на иконку настроек сверху справа, чтобы вживую менять скругление пузырей, размер текста, секунды, темное стекло и счетчик FPS.",
                now - 15_000L,
                false,
                false
        ));
        saveListLocked(p, defaults, 4);
    }

    private static void saveListLocked(SharedPreferences p, List<LocalMessage> list, long nextId) {
        JSONArray arr = new JSONArray();
        for (LocalMessage m : list) {
            try {
                JSONObject o = new JSONObject();
                o.put("id", m.id);
                o.put("text", m.text);
                o.put("ts", m.timestampMs);
                o.put("pinned", m.pinned);
                o.put("edited", m.edited);
                arr.put(o);
            } catch (Exception ignore) {
            }
        }
        p.edit()
                .putString(KEY_LOCAL_MESSAGES, arr.toString())
                .putBoolean(KEY_SEEDED, true)
                .putLong(KEY_NEXT_ID, nextId)
                .apply();
    }

    public static synchronized LocalMessage addLocalMessage(String text) {
        SharedPreferences p = prefs();
        ArrayList<LocalMessage> list = new ArrayList<>(loadLocalMessages());
        long id = p.getLong(KEY_NEXT_ID, list.size() + 1L);
        LocalMessage msg = new LocalMessage(id, text, System.currentTimeMillis(), false, false);
        list.add(msg);
        saveListLocked(p, list, id + 1L);
        return msg;
    }

    public static synchronized void updateLocalMessage(long id, String newText) {
        SharedPreferences p = prefs();
        ArrayList<LocalMessage> list = new ArrayList<>(loadLocalMessages());
        for (LocalMessage m : list) {
            if (m.id == id) {
                m.text = newText;
                m.edited = true;
                break;
            }
        }
        saveListLocked(p, list, p.getLong(KEY_NEXT_ID, list.size() + 1L));
    }

    public static synchronized void togglePinLocalMessage(long id) {
        SharedPreferences p = prefs();
        ArrayList<LocalMessage> list = new ArrayList<>(loadLocalMessages());
        for (LocalMessage m : list) {
            if (m.id == id) {
                m.pinned = !m.pinned;
                break;
            }
        }
        saveListLocked(p, list, p.getLong(KEY_NEXT_ID, list.size() + 1L));
    }

    public static synchronized void deleteLocalMessage(long id) {
        SharedPreferences p = prefs();
        ArrayList<LocalMessage> list = new ArrayList<>(loadLocalMessages());
        for (int i = 0; i < list.size(); i++) {
            if (list.get(i).id == id) {
                list.remove(i);
                break;
            }
        }
        saveListLocked(p, list, p.getLong(KEY_NEXT_ID, list.size() + 1L));
    }

    public static synchronized void clearLocalMessages() {
        SharedPreferences p = prefs();
        saveListLocked(p, new ArrayList<>(), 1L);
    }

    public static synchronized int getLocalMessageCount() {
        return loadLocalMessages().size();
    }
}
