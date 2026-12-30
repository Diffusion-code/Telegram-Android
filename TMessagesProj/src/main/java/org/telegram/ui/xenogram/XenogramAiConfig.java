package org.telegram.ui.xenogram;

import android.content.Context;
import android.content.SharedPreferences;
import android.text.TextUtils;

import org.telegram.messenger.ApplicationLoader;

public final class XenogramAiConfig {

    private static final String PREFS_NAME = "xenogram_ai_prefs";

    public static final String PROVIDER_GEMINI = "gemini";
    public static final String PROVIDER_OPENROUTER = "openrouter";

    public static final String REASONING_AUTO = "auto";
    public static final String REASONING_LOW = "low";
    public static final String REASONING_MEDIUM = "medium";
    public static final String REASONING_HIGH = "high";
    public static final String REASONING_XHIGH = "xhigh";

    public static final String DEFAULT_GEMINI_MODEL = "gemini-3.8-flash";
    public static final String DEFAULT_OPENROUTER_MODEL = "google/gemini-2.5-flash";

    private static final String KEY_PROVIDER = "provider";
    private static final String KEY_GEMINI_API_KEY = "gemini_api_key";
    private static final String KEY_OPENROUTER_API_KEY = "openrouter_api_key";

    private static final String KEY_GEMINI_MODEL_ID = "gemini_model_id";
    private static final String KEY_GEMINI_MODEL_NAME = "gemini_model_name";
    private static final String KEY_GEMINI_MODEL_THINKING = "gemini_model_thinking";
    private static final String KEY_GEMINI_MODEL_AUDIO = "gemini_model_audio";
    private static final String KEY_GEMINI_MODEL_VISION = "gemini_model_vision";
    private static final String KEY_GEMINI_MODEL_CTX = "gemini_model_ctx";

    private static final String KEY_OR_MODEL_ID = "or_model_id";
    private static final String KEY_OR_MODEL_NAME = "or_model_name";
    private static final String KEY_OR_MODEL_PRICE = "or_model_price";
    private static final String KEY_OR_MODEL_CTX = "or_model_ctx";
    private static final String KEY_OR_MODEL_REASONING = "or_model_reasoning";
    private static final String KEY_OR_MODEL_AUDIO = "or_model_audio";
    private static final String KEY_OR_MODEL_VISION = "or_model_vision";

    private static final String KEY_REASONING_LEVEL = "reasoning_level";
    private static final String KEY_TARGET_LANGUAGE = "target_language";
    private static final String KEY_VOICE_TRANSCRIBE = "voice_transcribe_enabled";
    private static final String KEY_CUSTOM_SYSTEM_PROMPT = "custom_system_prompt";

    private XenogramAiConfig() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static String getProvider() {
        try {
            String saved = prefs().getString(KEY_PROVIDER, null);
            if (PROVIDER_GEMINI.equals(saved) || PROVIDER_OPENROUTER.equals(saved)) {
                return saved;
            }
            if (!hasGeminiKey() && hasOpenRouterKey()) {
                return PROVIDER_OPENROUTER;
            }
        } catch (Exception ignore) {
        }
        return PROVIDER_GEMINI;
    }

    public static void setProvider(String provider) {
        String value = PROVIDER_OPENROUTER.equals(provider) ? PROVIDER_OPENROUTER : PROVIDER_GEMINI;
        prefs().edit().putString(KEY_PROVIDER, value).apply();
    }

    public static String getGeminiApiKey() {
        try {
            String key = prefs().getString(KEY_GEMINI_API_KEY, "");
            return key == null ? "" : key.trim();
        } catch (Exception ignore) {
            return "";
        }
    }

    public static void setGeminiApiKey(String key) {
        String clean = key == null ? "" : key.trim();
        prefs().edit().putString(KEY_GEMINI_API_KEY, clean).apply();
    }

    public static String getOpenRouterApiKey() {
        try {
            String key = prefs().getString(KEY_OPENROUTER_API_KEY, "");
            return key == null ? "" : key.trim();
        } catch (Exception ignore) {
            return "";
        }
    }

    public static void setOpenRouterApiKey(String key) {
        String clean = key == null ? "" : key.trim();
        prefs().edit().putString(KEY_OPENROUTER_API_KEY, clean).apply();
    }

    public static boolean hasGeminiKey() {
        return !TextUtils.isEmpty(getGeminiApiKey());
    }

    public static boolean hasOpenRouterKey() {
        return !TextUtils.isEmpty(getOpenRouterApiKey());
    }

    public static boolean hasActiveApiKey() {
        if (PROVIDER_OPENROUTER.equals(getProvider())) {
            return hasOpenRouterKey();
        }
        return hasGeminiKey();
    }

    public static String maskKey(String key) {
        if (TextUtils.isEmpty(key)) {
            return "Не задан";
        }
        String k = key.trim();
        if (k.length() <= 8) {
            return "****";
        }
        return k.substring(0, 4) + "..." + k.substring(k.length() - 4);
    }

    public static String getGeminiModelId() {
        try {
            String id = prefs().getString(KEY_GEMINI_MODEL_ID, DEFAULT_GEMINI_MODEL);
            return TextUtils.isEmpty(id) ? DEFAULT_GEMINI_MODEL : id.trim();
        } catch (Exception ignore) {
            return DEFAULT_GEMINI_MODEL;
        }
    }

    public static String getGeminiModelName() {
        try {
            String name = prefs().getString(KEY_GEMINI_MODEL_NAME, "");
            return TextUtils.isEmpty(name) ? getGeminiModelId() : name.trim();
        } catch (Exception ignore) {
            return getGeminiModelId();
        }
    }

    public static boolean isGeminiModelThinking() {
        try {
            return prefs().getBoolean(KEY_GEMINI_MODEL_THINKING, true);
        } catch (Exception ignore) {
            return true;
        }
    }

    public static boolean isGeminiModelAudio() {
        try {
            return prefs().getBoolean(KEY_GEMINI_MODEL_AUDIO, true);
        } catch (Exception ignore) {
            return true;
        }
    }

    public static boolean isGeminiModelVision() {
        try {
            return prefs().getBoolean(KEY_GEMINI_MODEL_VISION, true);
        } catch (Exception ignore) {
            return true;
        }
    }

    public static void setGeminiModel(XenogramAiModel model) {
        if (model == null || TextUtils.isEmpty(model.id)) {
            return;
        }
        prefs().edit()
                .putString(KEY_GEMINI_MODEL_ID, model.id)
                .putString(KEY_GEMINI_MODEL_NAME, model.getDisplayName())
                .putBoolean(KEY_GEMINI_MODEL_THINKING, model.supportsReasoning)
                .putBoolean(KEY_GEMINI_MODEL_AUDIO, model.supportsAudio)
                .putBoolean(KEY_GEMINI_MODEL_VISION, model.supportsVision)
                .putInt(KEY_GEMINI_MODEL_CTX, model.contextLength)
                .apply();
    }

    public static String getOpenRouterModelId() {
        try {
            String id = prefs().getString(KEY_OR_MODEL_ID, DEFAULT_OPENROUTER_MODEL);
            return TextUtils.isEmpty(id) ? DEFAULT_OPENROUTER_MODEL : id.trim();
        } catch (Exception ignore) {
            return DEFAULT_OPENROUTER_MODEL;
        }
    }

    public static String getOpenRouterModelName() {
        try {
            String name = prefs().getString(KEY_OR_MODEL_NAME, "");
            return TextUtils.isEmpty(name) ? getOpenRouterModelId() : name.trim();
        } catch (Exception ignore) {
            return getOpenRouterModelId();
        }
    }

    public static String getOpenRouterModelPriceBadge() {
        try {
            return prefs().getString(KEY_OR_MODEL_PRICE, "");
        } catch (Exception ignore) {
            return "";
        }
    }

    public static int getOpenRouterModelContext() {
        try {
            return prefs().getInt(KEY_OR_MODEL_CTX, 0);
        } catch (Exception ignore) {
            return 0;
        }
    }

    public static boolean isOpenRouterModelReasoning() {
        try {
            return prefs().getBoolean(KEY_OR_MODEL_REASONING, false);
        } catch (Exception ignore) {
            return false;
        }
    }

    public static boolean isOpenRouterModelAudio() {
        try {
            return prefs().getBoolean(KEY_OR_MODEL_AUDIO, false);
        } catch (Exception ignore) {
            return false;
        }
    }

    public static boolean isOpenRouterModelVision() {
        try {
            return prefs().getBoolean(KEY_OR_MODEL_VISION, true);
        } catch (Exception ignore) {
            return true;
        }
    }

    public static void setOpenRouterModel(XenogramAiModel model) {
        if (model == null || TextUtils.isEmpty(model.id)) {
            return;
        }
        prefs().edit()
                .putString(KEY_OR_MODEL_ID, model.id)
                .putString(KEY_OR_MODEL_NAME, model.getDisplayName())
                .putString(KEY_OR_MODEL_PRICE, model.formatPriceBadge())
                .putInt(KEY_OR_MODEL_CTX, model.contextLength)
                .putBoolean(KEY_OR_MODEL_REASONING, model.supportsReasoning)
                .putBoolean(KEY_OR_MODEL_AUDIO, model.supportsAudio)
                .putBoolean(KEY_OR_MODEL_VISION, model.supportsVision)
                .apply();
    }

    public static String getActiveModelId() {
        return PROVIDER_OPENROUTER.equals(getProvider()) ? getOpenRouterModelId() : getGeminiModelId();
    }

    public static String getActiveModelDisplayName() {
        return PROVIDER_OPENROUTER.equals(getProvider()) ? getOpenRouterModelName() : getGeminiModelName();
    }

    public static String getActiveProviderLabel() {
        return PROVIDER_OPENROUTER.equals(getProvider()) ? "OpenRouter" : "Gemini";
    }

    public static boolean isActiveModelReasoningSupported() {
        return PROVIDER_OPENROUTER.equals(getProvider()) ? isOpenRouterModelReasoning() : isGeminiModelThinking();
    }

    public static boolean isActiveModelAudioSupported() {
        return PROVIDER_OPENROUTER.equals(getProvider()) ? isOpenRouterModelAudio() : isGeminiModelAudio();
    }

    public static boolean isActiveModelVisionSupported() {
        return PROVIDER_OPENROUTER.equals(getProvider()) ? isOpenRouterModelVision() : isGeminiModelVision();
    }

    public static String getActiveSummaryLine() {
        if (!hasActiveApiKey()) {
            return "Не настроен";
        }
        String model = getActiveModelId();
        int slash = model.lastIndexOf('/');
        if (slash >= 0 && slash < model.length() - 1) {
            model = model.substring(slash + 1);
        }
        return getActiveProviderLabel() + " · " + model;
    }

    public static String getReasoningLevel() {
        try {
            String value = prefs().getString(KEY_REASONING_LEVEL, REASONING_AUTO);
            if (REASONING_LOW.equals(value) || REASONING_MEDIUM.equals(value)
                    || REASONING_HIGH.equals(value) || REASONING_XHIGH.equals(value)) {
                return value;
            }
        } catch (Exception ignore) {
        }
        return REASONING_AUTO;
    }

    public static void setReasoningLevel(String level) {
        prefs().edit().putString(KEY_REASONING_LEVEL, level == null ? REASONING_AUTO : level).apply();
    }

    public static String getReasoningLevelLabel(String level) {
        if (REASONING_LOW.equals(level)) {
            return "Низкий (low)";
        } else if (REASONING_MEDIUM.equals(level)) {
            return "Средний (medium)";
        } else if (REASONING_HIGH.equals(level)) {
            return "Высокий (high)";
        } else if (REASONING_XHIGH.equals(level)) {
            return "Максимум (xhigh)";
        }
        return "Авто";
    }

    public static String getTargetLanguage() {
        try {
            String lang = prefs().getString(KEY_TARGET_LANGUAGE, "Русский");
            return TextUtils.isEmpty(lang) ? "Русский" : lang.trim();
        } catch (Exception ignore) {
            return "Русский";
        }
    }

    public static void setTargetLanguage(String lang) {
        String clean = lang == null ? "" : lang.trim();
        prefs().edit().putString(KEY_TARGET_LANGUAGE, TextUtils.isEmpty(clean) ? "Русский" : clean).apply();
    }

    public static boolean isVoiceTranscribeEnabled() {
        try {
            return prefs().getBoolean(KEY_VOICE_TRANSCRIBE, true);
        } catch (Exception ignore) {
            return true;
        }
    }

    public static void setVoiceTranscribeEnabled(boolean enabled) {
        prefs().edit().putBoolean(KEY_VOICE_TRANSCRIBE, enabled).apply();
    }

    public static String getCustomSystemPrompt() {
        try {
            String p = prefs().getString(KEY_CUSTOM_SYSTEM_PROMPT, "");
            return p == null ? "" : p.trim();
        } catch (Exception ignore) {
            return "";
        }
    }

    public static void setCustomSystemPrompt(String prompt) {
        String clean = prompt == null ? "" : prompt.trim();
        prefs().edit().putString(KEY_CUSTOM_SYSTEM_PROMPT, clean).apply();
    }
}
