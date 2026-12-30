package org.telegram.ui.xenogram;

import android.text.TextUtils;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Locale;

public class XenogramAiModel {

    public String id = "";
    public String name = "";
    public String description = "";
    public String provider = XenogramAiConfig.PROVIDER_OPENROUTER;
    public int contextLength = 0;
    public double promptPerMillion = -1.0;
    public double completionPerMillion = -1.0;
    public boolean isFree = false;
    public boolean supportsReasoning = false;
    public boolean supportsAudio = false;
    public boolean supportsVision = false;

    public JSONObject toJson() {
        JSONObject obj = new JSONObject();
        try {
            obj.put("id", id);
            obj.put("name", name);
            obj.put("description", description);
            obj.put("provider", provider);
            obj.put("contextLength", contextLength);
            obj.put("promptPerMillion", promptPerMillion);
            obj.put("completionPerMillion", completionPerMillion);
            obj.put("isFree", isFree);
            obj.put("supportsReasoning", supportsReasoning);
            obj.put("supportsAudio", supportsAudio);
            obj.put("supportsVision", supportsVision);
        } catch (Exception ignore) {
        }
        return obj;
    }

    public static XenogramAiModel fromJson(JSONObject obj) {
        if (obj == null) {
            return null;
        }
        XenogramAiModel m = new XenogramAiModel();
        m.id = obj.optString("id", "");
        m.name = obj.optString("name", m.id);
        m.description = obj.optString("description", "");
        m.provider = obj.optString("provider", XenogramAiConfig.PROVIDER_OPENROUTER);
        m.contextLength = obj.optInt("contextLength", 0);
        m.promptPerMillion = obj.optDouble("promptPerMillion", -1.0);
        m.completionPerMillion = obj.optDouble("completionPerMillion", -1.0);
        m.isFree = obj.optBoolean("isFree", false);
        m.supportsReasoning = obj.optBoolean("supportsReasoning", false);
        m.supportsAudio = obj.optBoolean("supportsAudio", false);
        m.supportsVision = obj.optBoolean("supportsVision", false);
        return TextUtils.isEmpty(m.id) ? null : m;
    }

    public String getDisplayName() {
        return TextUtils.isEmpty(name) ? id : name;
    }

    public static String formatUsd(double value) {
        if (value <= 0.0) {
            return "0";
        }
        if (value < 0.01) {
            return String.format(Locale.US, "%.4f", value);
        }
        if (value < 0.1) {
            return String.format(Locale.US, "%.3f", value);
        }
        if (value < 10.0) {
            return String.format(Locale.US, "%.2f", value);
        }
        return String.format(Locale.US, "%.1f", value);
    }

    public String formatPriceBadge() {
        if (XenogramAiConfig.PROVIDER_GEMINI.equals(provider)) {
            return "Gemini API";
        }
        if (isFree) {
            return "Free";
        }
        if (promptPerMillion < 0.0 || completionPerMillion < 0.0) {
            return "Динам.";
        }
        return "$" + formatUsd(promptPerMillion) + " / $" + formatUsd(completionPerMillion);
    }

    public String formatPriceDetail() {
        if (XenogramAiConfig.PROVIDER_GEMINI.equals(provider)) {
            return "По тарифу Google AI Studio (Interactions API)";
        }
        if (isFree) {
            return "Бесплатно ($0 вход / $0 выход за 1M токенов)";
        }
        if (promptPerMillion < 0.0 || completionPerMillion < 0.0) {
            return "Динамическая цена (зависит от выбранного маршрута)";
        }
        return "Вход $" + formatUsd(promptPerMillion) + " · Выход $" + formatUsd(completionPerMillion) + " за 1M токенов";
    }

    public String formatContext() {
        if (contextLength <= 0) {
            return "";
        }
        if (contextLength >= 1_000_000) {
            double millions = contextLength / 1_000_000.0;
            if (Math.abs(millions - Math.rint(millions)) < 0.08) {
                return Math.round(millions) + "M";
            }
            return String.format(Locale.US, "%.1fM", millions);
        }
        if (contextLength >= 1_000) {
            return Math.round(contextLength / 1_000.0f) + "K";
        }
        return String.valueOf(contextLength);
    }

    public String formatMetaLine() {
        ArrayList<String> parts = new ArrayList<>(4);
        String ctx = formatContext();
        if (!TextUtils.isEmpty(ctx)) {
            parts.add(ctx);
        }
        if (supportsAudio) {
            parts.add("Аудио");
        }
        if (supportsVision) {
            parts.add("Фото");
        }
        if (supportsReasoning) {
            parts.add("Thinking");
        }
        return TextUtils.join(" · ", parts);
    }

    public boolean matchesQuery(String lowerQuery) {
        if (TextUtils.isEmpty(lowerQuery)) {
            return true;
        }
        String haystack = (id + " " + name + " " + description).toLowerCase(Locale.ROOT);
        String[] tokens = lowerQuery.trim().split("\\s+");
        for (String token : tokens) {
            if (token.isEmpty()) {
                continue;
            }
            if ((token.equals("free") || token.startsWith("бесплат")) && isFree) {
                continue;
            }
            if ((token.equals("audio") || token.startsWith("аудио") || token.startsWith("голос")) && supportsAudio) {
                continue;
            }
            if ((token.equals("vision") || token.equals("image") || token.startsWith("фото")) && supportsVision) {
                continue;
            }
            if ((token.startsWith("think") || token.startsWith("reason") || token.startsWith("размыш")) && supportsReasoning) {
                continue;
            }
            if (!haystack.contains(token)) {
                return false;
            }
        }
        return true;
    }

    public double sortPriceValue() {
        if (isFree) {
            return 0.0;
        }
        if (promptPerMillion < 0.0 || completionPerMillion < 0.0) {
            return Double.MAX_VALUE / 2.0;
        }
        return promptPerMillion + completionPerMillion * 2.0;
    }
}
