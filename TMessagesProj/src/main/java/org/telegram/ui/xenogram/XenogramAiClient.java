package org.telegram.ui.xenogram;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.text.TextUtils;
import android.util.Base64;

import org.json.JSONArray;
import org.json.JSONObject;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

public final class XenogramAiClient {

    private static final ExecutorService EXECUTOR = Executors.newCachedThreadPool();

    private static final String GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta";
    private static final String GEMINI_API_REVISION = "2026-05-20";
    private static final String OPENROUTER_BASE = "https://openrouter.ai/api/v1";
    private static final long MAX_MEDIA_BYTES = 15L * 1024L * 1024L;
    private static final long MODEL_CACHE_TTL_MS = 10L * 60L * 1000L;

    private XenogramAiClient() {
    }

    public interface Callback<T> {
        void onSuccess(T result);
        void onError(String error);
    }

    public static class CancelHandle {
        public final AtomicBoolean cancelled = new AtomicBoolean(false);
        volatile HttpURLConnection activeConn;

        public void cancel() {
            cancelled.set(true);
            HttpURLConnection conn = activeConn;
            if (conn != null) {
                EXECUTOR.execute(() -> {
                    try {
                        conn.disconnect();
                    } catch (Exception ignore) {
                    }
                });
            }
        }

        public boolean isCancelled() {
            return cancelled.get();
        }
    }

    public static class MediaPart {
        public final String type;
        public final String mimeType;
        public final String base64Data;
        public final String audioFormat;

        public MediaPart(String type, String mimeType, String base64Data, String audioFormat) {
            this.type = type;
            this.mimeType = mimeType;
            this.base64Data = base64Data;
            this.audioFormat = audioFormat;
        }
    }

    private static File getCacheFile(String provider) {
        String name = XenogramAiConfig.PROVIDER_OPENROUTER.equals(provider)
                ? "xenogram_models_openrouter.json"
                : "xenogram_models_gemini.json";
        return new File(ApplicationLoader.applicationContext.getCacheDir(), name);
    }

    public static boolean isCacheFresh(String provider) {
        try {
            File file = getCacheFile(provider);
            if (!file.exists() || file.length() < 10) {
                return false;
            }
            return (System.currentTimeMillis() - file.lastModified()) < MODEL_CACHE_TTL_MS;
        } catch (Exception ignore) {
            return false;
        }
    }

    public static ArrayList<XenogramAiModel> loadCachedModels(String provider) {
        ArrayList<XenogramAiModel> result = new ArrayList<>();
        try {
            File file = getCacheFile(provider);
            if (!file.exists() || file.length() < 4) {
                return result;
            }
            String text = readFileText(file);
            JSONArray arr = new JSONArray(text);
            for (int i = 0; i < arr.length(); i++) {
                XenogramAiModel model = XenogramAiModel.fromJson(arr.optJSONObject(i));
                if (model != null) {
                    result.add(model);
                }
            }
        } catch (Exception ignore) {
        }
        return result;
    }

    private static void saveCachedModels(String provider, List<XenogramAiModel> models) {
        try {
            JSONArray arr = new JSONArray();
            for (XenogramAiModel m : models) {
                arr.put(m.toJson());
            }
            File file = getCacheFile(provider);
            try (FileOutputStream out = new FileOutputStream(file)) {
                out.write(arr.toString().getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception ignore) {
        }
    }

    public static CancelHandle fetchModels(String provider, Callback<ArrayList<XenogramAiModel>> callback) {
        CancelHandle handle = new CancelHandle();
        EXECUTOR.execute(() -> {
            try {
                ArrayList<XenogramAiModel> list;
                if (XenogramAiConfig.PROVIDER_OPENROUTER.equals(provider)) {
                    list = fetchOpenRouterModels(handle);
                } else {
                    list = fetchGeminiModels(handle);
                }
                if (handle.isCancelled()) {
                    return;
                }
                saveCachedModels(provider, list);
                ArrayList<XenogramAiModel> finalList = list;
                AndroidUtilities.runOnUIThread(() -> {
                    if (!handle.isCancelled()) {
                        callback.onSuccess(finalList);
                    }
                });
            } catch (Exception e) {
                if (!handle.isCancelled()) {
                    String msg = e.getMessage() != null ? e.getMessage() : "Не удалось загрузить модели";
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!handle.isCancelled()) {
                            callback.onError(msg);
                        }
                    });
                }
            }
        });
        return handle;
    }

    private static ArrayList<XenogramAiModel> fetchOpenRouterModels(CancelHandle handle) throws Exception {
        String key = XenogramAiConfig.getOpenRouterApiKey();
        HttpURLConnection conn = openConnection(OPENROUTER_BASE + "/models", "GET", 15000, 30000);
        handle.activeConn = conn;
        conn.setRequestProperty("Accept", "application/json");
        if (!TextUtils.isEmpty(key)) {
            conn.setRequestProperty("Authorization", "Bearer " + key);
        }
        String body = readHttpResponse(conn, "OpenRouter");
        JSONObject root = new JSONObject(body);
        JSONArray data = root.optJSONArray("data");
        ArrayList<XenogramAiModel> result = new ArrayList<>();
        if (data == null) {
            return result;
        }
        for (int i = 0; i < data.length(); i++) {
            JSONObject o = data.optJSONObject(i);
            if (o == null) {
                continue;
            }
            String id = o.optString("id", "").trim();
            if (TextUtils.isEmpty(id)) {
                continue;
            }
            XenogramAiModel m = new XenogramAiModel();
            m.provider = XenogramAiConfig.PROVIDER_OPENROUTER;
            m.id = id;
            String name = o.optString("name", id).trim();
            m.name = TextUtils.isEmpty(name) ? id : name;
            String desc = o.optString("description", "").trim();
            if (desc.length() > 280) {
                desc = desc.substring(0, 277) + "...";
            }
            m.description = desc;
            m.contextLength = o.optInt("context_length", 0);

            JSONObject pricing = o.optJSONObject("pricing");
            if (pricing != null) {
                double p = parsePerMillion(pricing.optString("prompt", ""));
                double c = parsePerMillion(pricing.optString("completion", ""));
                m.promptPerMillion = p;
                m.completionPerMillion = c;
                m.isFree = (p == 0.0 && c == 0.0) || id.endsWith(":free");
            } else {
                m.isFree = id.endsWith(":free");
            }

            JSONObject arch = o.optJSONObject("architecture");
            if (arch != null) {
                JSONArray inputs = arch.optJSONArray("input_modalities");
                if (inputs != null) {
                    for (int j = 0; j < inputs.length(); j++) {
                        String mod = inputs.optString(j, "").toLowerCase(Locale.ROOT);
                        if ("audio".equals(mod)) {
                            m.supportsAudio = true;
                        } else if ("image".equals(mod)) {
                            m.supportsVision = true;
                        }
                    }
                }
            }

            JSONArray params = o.optJSONArray("supported_parameters");
            if (params != null) {
                for (int j = 0; j < params.length(); j++) {
                    String param = params.optString(j, "").toLowerCase(Locale.ROOT);
                    if ("reasoning".equals(param) || "include_reasoning".equals(param)) {
                        m.supportsReasoning = true;
                        break;
                    }
                }
            }
            if (!m.supportsReasoning && o.optJSONObject("reasoning") != null) {
                m.supportsReasoning = true;
            }
            result.add(m);
        }
        return result;
    }

    private static ArrayList<XenogramAiModel> fetchGeminiModels(CancelHandle handle) throws Exception {
        String key = XenogramAiConfig.getGeminiApiKey();
        if (TextUtils.isEmpty(key)) {
            throw new IllegalStateException("Сначала введите ключ Gemini API в настройках ИИ.");
        }
        HttpURLConnection conn = openConnection(GEMINI_BASE + "/models?pageSize=200", "GET", 15000, 30000);
        handle.activeConn = conn;
        conn.setRequestProperty("Accept", "application/json");
        conn.setRequestProperty("x-goog-api-key", key);
        String body = readHttpResponse(conn, "Gemini");
        JSONObject root = new JSONObject(body);
        JSONArray models = root.optJSONArray("models");
        ArrayList<XenogramAiModel> result = new ArrayList<>();
        if (models == null) {
            return result;
        }
        for (int i = 0; i < models.length(); i++) {
            JSONObject o = models.optJSONObject(i);
            if (o == null) {
                continue;
            }
            JSONArray methods = o.optJSONArray("supportedGenerationMethods");
            boolean canGenerate = false;
            if (methods != null) {
                for (int j = 0; j < methods.length(); j++) {
                    if ("generateContent".equals(methods.optString(j, ""))) {
                        canGenerate = true;
                        break;
                    }
                }
            }
            if (!canGenerate) {
                continue;
            }
            String fullName = o.optString("name", "").trim();
            if (TextUtils.isEmpty(fullName)) {
                continue;
            }
            String id = fullName.startsWith("models/") ? fullName.substring(7) : fullName;
            String lowerId = id.toLowerCase(Locale.ROOT);
            if (lowerId.contains("embedding") || lowerId.contains("aqa") || lowerId.contains("imagen") || lowerId.contains("veo") || lowerId.contains("-tts")) {
                continue;
            }
            XenogramAiModel m = new XenogramAiModel();
            m.provider = XenogramAiConfig.PROVIDER_GEMINI;
            m.id = id;
            String display = o.optString("displayName", id).trim();
            m.name = TextUtils.isEmpty(display) ? id : display;
            String desc = o.optString("description", "").trim();
            if (desc.length() > 280) {
                desc = desc.substring(0, 277) + "...";
            }
            m.description = desc;
            m.contextLength = o.optInt("inputTokenLimit", 0);
            m.supportsReasoning = o.optBoolean("thinking", false);
            boolean isGemma = lowerId.startsWith("gemma");
            boolean isModernGemini = lowerId.startsWith("gemini-2") || lowerId.startsWith("gemini-3") || lowerId.startsWith("gemini-4") || lowerId.startsWith("gemini-flash") || lowerId.startsWith("gemini-pro");
            m.supportsVision = !isGemma && isModernGemini;
            m.supportsAudio = !isGemma && isModernGemini;
            result.add(m);
        }
        return result;
    }

    public static CancelHandle testConnection(Callback<String> callback) {
        String provider = XenogramAiConfig.getProvider();
        CancelHandle handle = new CancelHandle();
        EXECUTOR.execute(() -> {
            long start = System.currentTimeMillis();
            try {
                if (XenogramAiConfig.PROVIDER_OPENROUTER.equals(provider)) {
                    String key = XenogramAiConfig.getOpenRouterApiKey();
                    if (TextUtils.isEmpty(key)) {
                        throw new IllegalStateException("Ключ OpenRouter API не задан.");
                    }
                    ArrayList<XenogramAiModel> models = fetchOpenRouterModels(handle);
                    saveCachedModels(provider, models);
                    long elapsed = System.currentTimeMillis() - start;
                    String msg = "OpenRouter OK (" + elapsed + " мс, моделей: " + models.size() + ")";
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!handle.isCancelled()) callback.onSuccess(msg);
                    });
                } else {
                    String key = XenogramAiConfig.getGeminiApiKey();
                    if (TextUtils.isEmpty(key)) {
                        throw new IllegalStateException("Ключ Gemini API не задан.");
                    }
                    ArrayList<XenogramAiModel> models = fetchGeminiModels(handle);
                    saveCachedModels(provider, models);
                    long elapsed = System.currentTimeMillis() - start;
                    String msg = "Gemini OK (" + elapsed + " мс, моделей: " + models.size() + ")";
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!handle.isCancelled()) callback.onSuccess(msg);
                    });
                }
            } catch (Exception e) {
                if (!handle.isCancelled()) {
                    String msg = e.getMessage() != null ? e.getMessage() : "Ошибка подключения";
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!handle.isCancelled()) callback.onError(msg);
                    });
                }
            }
        });
        return handle;
    }

    public static CancelHandle generate(
            String systemPrompt,
            String userPrompt,
            List<MediaPart> mediaParts,
            boolean preferGeminiForAudio,
            Callback<String> callback
    ) {
        CancelHandle handle = new CancelHandle();
        EXECUTOR.execute(() -> {
            try {
                String combinedSystem = combineSystemPrompt(systemPrompt);
                boolean hasAudioOrVideo = false;
                if (mediaParts != null) {
                    for (MediaPart part : mediaParts) {
                        if (part != null && ("audio".equals(part.type) || "video".equals(part.type))) {
                            hasAudioOrVideo = true;
                            break;
                        }
                    }
                }

                String provider = XenogramAiConfig.getProvider();
                boolean useGemini = XenogramAiConfig.PROVIDER_GEMINI.equals(provider);

                if (!useGemini && hasAudioOrVideo && !XenogramAiConfig.isOpenRouterModelAudio()) {
                    if (preferGeminiForAudio && XenogramAiConfig.hasGeminiKey()) {
                        useGemini = true;
                    } else {
                        throw new IllegalStateException("Выбранная модель OpenRouter не поддерживает аудио. Выберите аудио-модель в поиске (фильтр «Аудио») или добавьте ключ Gemini API.");
                    }
                }

                String answer;
                if (useGemini) {
                    answer = callGeminiInteractions(handle, combinedSystem, userPrompt, mediaParts);
                } else {
                    answer = callOpenRouterChat(handle, combinedSystem, userPrompt, mediaParts);
                }
                if (handle.isCancelled()) {
                    return;
                }
                String clean = answer == null ? "" : answer.trim();
                if (TextUtils.isEmpty(clean)) {
                    throw new IllegalStateException("Модель вернула пустой ответ.");
                }
                AndroidUtilities.runOnUIThread(() -> {
                    if (!handle.isCancelled()) {
                        callback.onSuccess(clean);
                    }
                });
            } catch (Exception e) {
                if (!handle.isCancelled()) {
                    String msg = e.getMessage() != null ? e.getMessage() : "Ошибка запроса к ИИ";
                    AndroidUtilities.runOnUIThread(() -> {
                        if (!handle.isCancelled()) {
                            callback.onError(msg);
                        }
                    });
                }
            }
        });
        return handle;
    }

    private static String combineSystemPrompt(String base) {
        String custom = XenogramAiConfig.getCustomSystemPrompt();
        if (TextUtils.isEmpty(base)) {
            return custom;
        }
        if (TextUtils.isEmpty(custom)) {
            return base;
        }
        return base + "\n\nДополнительное указание пользователя:\n" + custom;
    }

    private static String callGeminiInteractions(
            CancelHandle handle,
            String systemPrompt,
            String userPrompt,
            List<MediaPart> mediaParts
    ) throws Exception {
        String key = XenogramAiConfig.getGeminiApiKey();
        if (TextUtils.isEmpty(key)) {
            throw new IllegalStateException("Ключ Gemini API не задан. Добавьте его в Настройки -> Xenogram -> ИИ.");
        }
        String modelId = XenogramAiConfig.getGeminiModelId();
        String reasoningLevel = XenogramAiConfig.getReasoningLevel();
        boolean includeThinkingLevel = XenogramAiConfig.isGeminiModelThinking()
                && !XenogramAiConfig.REASONING_AUTO.equals(reasoningLevel);

        try {
            return sendGeminiInteractionsOnce(handle, key, modelId, systemPrompt, userPrompt, mediaParts, includeThinkingLevel ? reasoningLevel : null);
        } catch (IllegalStateException e) {
            String err = e.getMessage() != null ? e.getMessage().toLowerCase(Locale.ROOT) : "";
            if (includeThinkingLevel && err.contains("400") && err.contains("thinking_level")) {
                return sendGeminiInteractionsOnce(handle, key, modelId, systemPrompt, userPrompt, mediaParts, null);
            }
            throw e;
        }
    }

    private static String sendGeminiInteractionsOnce(
            CancelHandle handle,
            String key,
            String modelId,
            String systemPrompt,
            String userPrompt,
            List<MediaPart> mediaParts,
            String thinkingLevel
    ) throws Exception {
        JSONObject payload = new JSONObject();
        payload.put("model", modelId);
        if (!TextUtils.isEmpty(systemPrompt)) {
            payload.put("system_instruction", systemPrompt);
        }
        if (mediaParts == null || mediaParts.isEmpty()) {
            payload.put("input", userPrompt == null ? "" : userPrompt);
        } else {
            JSONArray inputArr = new JSONArray();
            if (!TextUtils.isEmpty(userPrompt)) {
                JSONObject textObj = new JSONObject();
                textObj.put("type", "text");
                textObj.put("text", userPrompt);
                inputArr.put(textObj);
            }
            for (MediaPart part : mediaParts) {
                if (part == null || TextUtils.isEmpty(part.base64Data)) {
                    continue;
                }
                JSONObject mediaObj = new JSONObject();
                mediaObj.put("type", part.type);
                mediaObj.put("mime_type", part.mimeType);
                mediaObj.put("data", part.base64Data);
                inputArr.put(mediaObj);
            }
            payload.put("input", inputArr);
        }
        if (!TextUtils.isEmpty(thinkingLevel)) {
            JSONObject genCfg = new JSONObject();
            genCfg.put("thinking_level", thinkingLevel);
            payload.put("generation_config", genCfg);
        }

        HttpURLConnection conn = openConnection(GEMINI_BASE + "/interactions", "POST", 20000, 90000);
        handle.activeConn = conn;
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("x-goog-api-key", key);
        conn.setRequestProperty("Api-Revision", GEMINI_API_REVISION);
        writeBody(conn, payload.toString());

        String body = readHttpResponse(conn, "Gemini");
        JSONObject root = new JSONObject(body);
        return extractGeminiText(root);
    }

    private static String extractGeminiText(JSONObject root) {
        StringBuilder sb = new StringBuilder();
        JSONArray steps = root.optJSONArray("steps");
        if (steps != null) {
            for (int i = 0; i < steps.length(); i++) {
                JSONObject step = steps.optJSONObject(i);
                if (step == null) {
                    continue;
                }
                String stepType = step.optString("type", "");
                if (!TextUtils.isEmpty(stepType) && !"model_output".equals(stepType)) {
                    continue;
                }
                JSONArray content = step.optJSONArray("content");
                if (content == null) {
                    continue;
                }
                for (int j = 0; j < content.length(); j++) {
                    JSONObject block = content.optJSONObject(j);
                    if (block != null && "text".equals(block.optString("type", ""))) {
                        String t = block.optString("text", "");
                        if (!TextUtils.isEmpty(t)) {
                            if (sb.length() > 0) sb.append("\n");
                            sb.append(t);
                        }
                    }
                }
            }
            if (sb.length() > 0) {
                return sb.toString();
            }
        }
        JSONArray outputs = root.optJSONArray("outputs");
        if (outputs != null) {
            for (int i = 0; i < outputs.length(); i++) {
                JSONObject out = outputs.optJSONObject(i);
                if (out != null && "text".equals(out.optString("type", ""))) {
                    String t = out.optString("text", "");
                    if (!TextUtils.isEmpty(t)) {
                        if (sb.length() > 0) sb.append("\n");
                        sb.append(t);
                    }
                }
            }
            if (sb.length() > 0) {
                return sb.toString();
            }
        }
        return root.optString("output_text", "");
    }

    private static String callOpenRouterChat(
            CancelHandle handle,
            String systemPrompt,
            String userPrompt,
            List<MediaPart> mediaParts
    ) throws Exception {
        String key = XenogramAiConfig.getOpenRouterApiKey();
        if (TextUtils.isEmpty(key)) {
            throw new IllegalStateException("Ключ OpenRouter API не задан. Добавьте его в Настройки -> Xenogram -> ИИ.");
        }
        String modelId = XenogramAiConfig.getOpenRouterModelId();
        JSONObject payload = new JSONObject();
        payload.put("model", modelId);

        JSONArray messages = new JSONArray();
        if (!TextUtils.isEmpty(systemPrompt)) {
            JSONObject sys = new JSONObject();
            sys.put("role", "system");
            sys.put("content", systemPrompt);
            messages.put(sys);
        }

        JSONObject userMsg = new JSONObject();
        userMsg.put("role", "user");
        if (mediaParts == null || mediaParts.isEmpty()) {
            userMsg.put("content", userPrompt == null ? "" : userPrompt);
        } else {
            JSONArray contentArr = new JSONArray();
            if (!TextUtils.isEmpty(userPrompt)) {
                JSONObject textObj = new JSONObject();
                textObj.put("type", "text");
                textObj.put("text", userPrompt);
                contentArr.put(textObj);
            }
            for (MediaPart part : mediaParts) {
                if (part == null || TextUtils.isEmpty(part.base64Data)) {
                    continue;
                }
                if ("image".equals(part.type)) {
                    JSONObject img = new JSONObject();
                    img.put("type", "image_url");
                    JSONObject urlObj = new JSONObject();
                    urlObj.put("url", "data:" + part.mimeType + ";base64," + part.base64Data);
                    img.put("image_url", urlObj);
                    contentArr.put(img);
                } else if ("audio".equals(part.type) || "video".equals(part.type)) {
                    JSONObject aud = new JSONObject();
                    aud.put("type", "input_audio");
                    JSONObject audioObj = new JSONObject();
                    audioObj.put("data", part.base64Data);
                    audioObj.put("format", TextUtils.isEmpty(part.audioFormat) ? "ogg" : part.audioFormat);
                    aud.put("input_audio", audioObj);
                    contentArr.put(aud);
                }
            }
            userMsg.put("content", contentArr);
        }
        messages.put(userMsg);
        payload.put("messages", messages);

        String reasoningLevel = XenogramAiConfig.getReasoningLevel();
        if (XenogramAiConfig.isOpenRouterModelReasoning() && !XenogramAiConfig.REASONING_AUTO.equals(reasoningLevel)) {
            JSONObject reasoningObj = new JSONObject();
            reasoningObj.put("effort", reasoningLevel);
            payload.put("reasoning", reasoningObj);
        }

        HttpURLConnection conn = openConnection(OPENROUTER_BASE + "/chat/completions", "POST", 20000, 90000);
        handle.activeConn = conn;
        conn.setRequestProperty("Content-Type", "application/json; charset=UTF-8");
        conn.setRequestProperty("Authorization", "Bearer " + key);
        conn.setRequestProperty("HTTP-Referer", "https://github.com/Diffusion-code/Telegram-Android");
        conn.setRequestProperty("X-Title", "Xenogram");
        writeBody(conn, payload.toString());

        String body = readHttpResponse(conn, "OpenRouter");
        JSONObject root = new JSONObject(body);
        JSONArray choices = root.optJSONArray("choices");
        if (choices == null || choices.length() == 0) {
            return "";
        }
        JSONObject message = choices.optJSONObject(0).optJSONObject("message");
        if (message == null) {
            return "";
        }
        Object content = message.opt("content");
        if (content instanceof String) {
            return (String) content;
        }
        if (content instanceof JSONArray) {
            JSONArray arr = (JSONArray) content;
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject item = arr.optJSONObject(i);
                if (item != null && "text".equals(item.optString("type", ""))) {
                    String t = item.optString("text", "");
                    if (!TextUtils.isEmpty(t)) {
                        if (sb.length() > 0) sb.append("\n");
                        sb.append(t);
                    }
                }
            }
            return sb.toString();
        }
        return "";
    }

    public static MediaPart encodeImageFile(File file) throws Exception {
        if (file == null || !file.exists() || file.length() == 0) {
            throw new IllegalStateException("Файл изображения не найден.");
        }
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(file.getAbsolutePath(), bounds);
        int maxSide = Math.max(bounds.outWidth, bounds.outHeight);
        int inSampleSize = 1;
        while (maxSide / inSampleSize > 1280) {
            inSampleSize *= 2;
        }
        BitmapFactory.Options opts = new BitmapFactory.Options();
        opts.inSampleSize = inSampleSize;
        Bitmap bmp = BitmapFactory.decodeFile(file.getAbsolutePath(), opts);
        if (bmp == null) {
            throw new IllegalStateException("Не удалось декодировать изображение.");
        }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bmp.compress(Bitmap.CompressFormat.JPEG, 82, out);
        bmp.recycle();
        String b64 = Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        return new MediaPart("image", "image/jpeg", b64, null);
    }

    public static MediaPart encodeAudioOrVideoFile(File file, boolean isRoundVideo) throws Exception {
        if (file == null || !file.exists() || file.length() == 0) {
            throw new IllegalStateException("Медиафайл не найден или не загружен.");
        }
        if (file.length() > MAX_MEDIA_BYTES) {
            throw new IllegalStateException("Файл больше 15 МБ — слишком большой для прямой отправки.");
        }
        byte[] bytes = readFileBytes(file);
        String b64 = Base64.encodeToString(bytes, Base64.NO_WRAP);
        if (isRoundVideo) {
            return new MediaPart("video", "video/mp4", b64, "mp4");
        }
        String name = file.getName().toLowerCase(Locale.ROOT);
        if (name.endsWith(".mp3")) {
            return new MediaPart("audio", "audio/mpeg", b64, "mp3");
        } else if (name.endsWith(".wav")) {
            return new MediaPart("audio", "audio/wav", b64, "wav");
        } else if (name.endsWith(".m4a") || name.endsWith(".mp4")) {
            return new MediaPart("audio", "audio/mp4", b64, "m4a");
        } else if (name.endsWith(".flac")) {
            return new MediaPart("audio", "audio/flac", b64, "flac");
        }
        return new MediaPart("audio", "audio/ogg", b64, "ogg");
    }

    private static HttpURLConnection openConnection(String urlStr, String method, int connectMs, int readMs) throws Exception {
        URL url = new URL(urlStr);
        HttpURLConnection conn = (HttpURLConnection) url.openConnection();
        conn.setRequestMethod(method);
        conn.setConnectTimeout(connectMs);
        conn.setReadTimeout(readMs);
        conn.setUseCaches(false);
        return conn;
    }

    private static void writeBody(HttpURLConnection conn, String json) throws Exception {
        conn.setDoOutput(true);
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        try (OutputStream out = conn.getOutputStream()) {
            out.write(bytes);
            out.flush();
        }
    }

    private static String readHttpResponse(HttpURLConnection conn, String providerLabel) throws Exception {
        int code = conn.getResponseCode();
        InputStream stream = code >= 200 && code < 300 ? conn.getInputStream() : conn.getErrorStream();
        String body = readStream(stream);
        conn.disconnect();
        if (code < 200 || code >= 300) {
            String detail = extractErrorMessage(body);
            if (code == 401 || code == 403) {
                throw new IllegalStateException(providerLabel + " HTTP " + code + ": неверный ключ или нет доступа. " + detail);
            }
            if (code == 429) {
                throw new IllegalStateException(providerLabel + " HTTP 429: лимит запросов. " + detail);
            }
            throw new IllegalStateException(providerLabel + " HTTP " + code + (TextUtils.isEmpty(detail) ? "" : ": " + detail));
        }
        return body;
    }

    private static String extractErrorMessage(String body) {
        if (TextUtils.isEmpty(body)) {
            return "";
        }
        try {
            JSONObject obj = new JSONObject(body);
            JSONObject err = obj.optJSONObject("error");
            if (err != null) {
                String msg = err.optString("message", "");
                if (!TextUtils.isEmpty(msg)) {
                    return msg;
                }
            }
            String msg = obj.optString("message", "");
            if (!TextUtils.isEmpty(msg)) {
                return msg;
            }
        } catch (Exception ignore) {
        }
        String trimmed = body.trim();
        return trimmed.length() > 180 ? trimmed.substring(0, 177) + "..." : trimmed;
    }

    private static String readStream(InputStream is) throws Exception {
        if (is == null) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        try (BufferedReader br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            char[] buf = new char[4096];
            int read;
            while ((read = br.read(buf)) != -1) {
                sb.append(buf, 0, read);
            }
        }
        return sb.toString();
    }

    private static String readFileText(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file)) {
            return readStream(in);
        }
    }

    private static byte[] readFileBytes(File file) throws Exception {
        try (FileInputStream in = new FileInputStream(file);
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[8192];
            int read;
            while ((read = in.read(buf)) != -1) {
                out.write(buf, 0, read);
            }
            return out.toByteArray();
        }
    }

    private static double parsePerMillion(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return -1.0;
        }
        try {
            double v = Double.parseDouble(raw.trim());
            if (v < 0.0 || Double.isNaN(v) || Double.isInfinite(v)) {
                return -1.0;
            }
            return v * 1_000_000.0;
        } catch (Exception ignore) {
            return -1.0;
        }
    }
}
