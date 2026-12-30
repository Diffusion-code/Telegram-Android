package org.telegram.ui.xenogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.InputType;
import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.style.StyleSpan;
import android.text.style.TypefaceSpan;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.DialogObject;
import org.telegram.messenger.FileLoader;
import org.telegram.messenger.ImageLocation;
import org.telegram.messenger.LocaleController;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.R;
import org.telegram.messenger.UserObject;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.TLRPC;
import org.telegram.ui.ActionBar.ActionBarMenuSubItem;
import org.telegram.ui.ActionBar.ActionBarPopupWindow;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BottomSheet;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.ChatActivity;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.ChatActivityEnterView;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RadialProgressView;
import org.telegram.ui.Components.TranscribeButton;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class XenogramAiSheet {

    public static final int ACTION_TRANSLATE = 1;
    public static final int ACTION_SUMMARIZE = 2;
    public static final int ACTION_EXPLAIN = 3;
    public static final int ACTION_REPLY = 4;
    public static final int ACTION_TRANSCRIBE = 5;
    public static final int ACTION_VOICE_SUMMARY = 6;
    public static final int ACTION_DESCRIBE_IMAGE = 7;
    public static final int ACTION_ASK = 8;
    public static final int ACTION_SETTINGS = 9;

    private static final Pattern BOLD_PATTERN = Pattern.compile("\\*\\*(.+?)\\*\\*");
    private static final Pattern CODE_PATTERN = Pattern.compile("`([^`]+)`");

    private XenogramAiSheet() {
    }

    public static boolean canShowForMessage(MessageObject msg, MessageObject.GroupedMessages group) {
        if (msg == null || msg.messageOwner == null || msg.isSponsored()) {
            return false;
        }
        if (msg.isVoice() || msg.isRoundVideo()) {
            return true;
        }
        if (msg.type == MessageObject.TYPE_PHOTO) {
            return true;
        }
        return !TextUtils.isEmpty(extractMessageText(msg, group));
    }

    public static String extractMessageText(MessageObject msg, MessageObject.GroupedMessages group) {
        if (msg == null) {
            return "";
        }
        try {
            CharSequence translated = msg.getMessageTextToTranslate(group, null);
            if (!TextUtils.isEmpty(translated)) {
                return translated.toString().trim();
            }
        } catch (Exception ignore) {
        }
        if (msg.messageOwner != null && !TextUtils.isEmpty(msg.messageOwner.voiceTranscription)) {
            return msg.messageOwner.voiceTranscription.trim();
        }
        if (!TextUtils.isEmpty(msg.caption)) {
            return msg.caption.toString().trim();
        }
        if (!TextUtils.isEmpty(msg.messageText)) {
            return msg.messageText.toString().trim();
        }
        return "";
    }

    public static LinearLayout buildMessageAiSubmenu(
            Context context,
            Theme.ResourcesProvider resourcesProvider,
            MessageObject msg,
            MessageObject.GroupedMessages group,
            ActionBarPopupWindow.ActionBarPopupWindowLayout popupLayout,
            Utilities.Callback<Integer> onAction
    ) {
        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setMinimumWidth(dp(210));
        container.setBackgroundColor(Theme.getColor(Theme.key_actionBarDefaultSubmenuBackground, resourcesProvider));

        ActionBarMenuSubItem backCell = new ActionBarMenuSubItem(context, true, false, resourcesProvider);
        backCell.setItemHeight(44);
        backCell.setTextAndIcon(LocaleController.getString(R.string.Back), R.drawable.msg_arrow_back);
        backCell.getTextView().setPadding(LocaleController.isRTL ? 0 : dp(40), 0, LocaleController.isRTL ? dp(40) : 0, 0);
        backCell.setOnClickListener(v -> {
            if (popupLayout != null && popupLayout.getSwipeBack() != null) {
                popupLayout.getSwipeBack().closeForeground();
            }
        });
        container.addView(backCell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        container.addView(new ActionBarPopupWindow.GapView(context, resourcesProvider), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));

        String text = extractMessageText(msg, group);
        boolean hasText = !TextUtils.isEmpty(text);
        boolean isAudio = msg != null && (msg.isVoice() || msg.isRoundVideo());
        boolean isPhoto = msg != null && msg.type == MessageObject.TYPE_PHOTO;

        if (isAudio) {
            addSubItem(container, context, resourcesProvider, "Расшифровать голос", R.drawable.msg_premium_voice, () -> onAction.run(ACTION_TRANSCRIBE));
            addSubItem(container, context, resourcesProvider, "Суть голосового", R.drawable.msg_list, () -> onAction.run(ACTION_VOICE_SUMMARY));
        }
        if (isPhoto) {
            addSubItem(container, context, resourcesProvider, "Описать и текст (OCR)", R.drawable.msg_photoeditor, () -> onAction.run(ACTION_DESCRIBE_IMAGE));
        }
        if (hasText) {
            addSubItem(container, context, resourcesProvider, "Перевести (" + XenogramAiConfig.getTargetLanguage() + ")", R.drawable.msg_translate, () -> onAction.run(ACTION_TRANSLATE));
            addSubItem(container, context, resourcesProvider, "Кратко (суть)", R.drawable.msg_list, () -> onAction.run(ACTION_SUMMARIZE));
            addSubItem(container, context, resourcesProvider, "Объяснить проще", R.drawable.msg_info, () -> onAction.run(ACTION_EXPLAIN));
            addSubItem(container, context, resourcesProvider, "Предложить ответ", R.drawable.menu_reply, () -> onAction.run(ACTION_REPLY));
        }

        addSubItem(container, context, resourcesProvider, "Спросить ИИ...", R.drawable.msg_bot, () -> onAction.run(ACTION_ASK));

        container.addView(new ActionBarPopupWindow.GapView(context, resourcesProvider), LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 8));
        addSubItem(container, context, resourcesProvider, "Настройки ИИ", R.drawable.msg_settings, () -> onAction.run(ACTION_SETTINGS));
        return container;
    }

    private static void addSubItem(LinearLayout parent, Context context, Theme.ResourcesProvider rp, String text, int iconRes, Runnable onClick) {
        ActionBarMenuSubItem cell = new ActionBarMenuSubItem(context, false, false, rp);
        cell.setMinimumWidth(dp(210));
        cell.setTextAndIcon(text, iconRes);
        cell.setOnClickListener(v -> onClick.run());
        parent.addView(cell, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    public static void showMessageActionFallbackSheet(ChatActivity chatActivity, MessageObject msg, MessageObject.GroupedMessages group) {
        if (chatActivity == null || chatActivity.getParentActivity() == null) {
            return;
        }
        ArrayList<String> labels = new ArrayList<>();
        ArrayList<Integer> actions = new ArrayList<>();
        boolean isAudio = msg != null && (msg.isVoice() || msg.isRoundVideo());
        boolean isPhoto = msg != null && msg.type == MessageObject.TYPE_PHOTO;
        boolean hasText = !TextUtils.isEmpty(extractMessageText(msg, group));

        if (isAudio) {
            labels.add("Расшифровать голос");
            actions.add(ACTION_TRANSCRIBE);
            labels.add("Суть голосового");
            actions.add(ACTION_VOICE_SUMMARY);
        }
        if (isPhoto) {
            labels.add("Описать и текст (OCR)");
            actions.add(ACTION_DESCRIBE_IMAGE);
        }
        if (hasText) {
            labels.add("Перевести (" + XenogramAiConfig.getTargetLanguage() + ")");
            actions.add(ACTION_TRANSLATE);
            labels.add("Кратко (суть)");
            actions.add(ACTION_SUMMARIZE);
            labels.add("Объяснить проще");
            actions.add(ACTION_EXPLAIN);
            labels.add("Предложить ответ");
            actions.add(ACTION_REPLY);
        }
        labels.add("Спросить ИИ...");
        actions.add(ACTION_ASK);
        labels.add("Настройки ИИ");
        actions.add(ACTION_SETTINGS);

        new AlertDialog.Builder(chatActivity.getParentActivity(), chatActivity.getResourceProvider())
                .setTitle("Xenogram ИИ")
                .setItems(labels.toArray(new String[0]), (d, which) -> handleMessageAction(chatActivity, msg, group, actions.get(which)))
                .setNegativeButton("Отмена", null)
                .show();
    }

    public static void handleMessageAction(ChatActivity chatActivity, MessageObject msg, MessageObject.GroupedMessages group, int action) {
        if (chatActivity == null || chatActivity.getParentActivity() == null) {
            return;
        }
        if (action == ACTION_SETTINGS) {
            chatActivity.presentFragment(new XenogramAiSettingsActivity());
            return;
        }
        if (!XenogramAiConfig.hasActiveApiKey()) {
            showNeedKeyDialog(chatActivity);
            return;
        }
        String text = extractMessageText(msg, group);
        String lang = XenogramAiConfig.getTargetLanguage();

        if (action == ACTION_ASK) {
            showAskPromptDialog(chatActivity, msg, text);
            return;
        }

        if (action == ACTION_TRANSLATE) {
            String sys = "Ты точный переводчик. Переведи текст на язык: " + lang + ". Сохраняй смысл, тон, имена и ссылки. Верни только перевод без вступлений.";
            showResultSheet(chatActivity, "Перевод (" + lang + ")", sys, text, null, false, null);
        } else if (action == ACTION_SUMMARIZE) {
            String sys = "Ты лаконичный ассистент. Сделай краткую выжимку сообщения (2-5 коротких пунктов) на языке: " + lang + ".";
            showResultSheet(chatActivity, "Краткая суть", sys, text, null, false, null);
        } else if (action == ACTION_EXPLAIN) {
            String sys = "Объясни это сообщение максимально просто и понятно на языке: " + lang + ". Коротко и по делу.";
            showResultSheet(chatActivity, "Объяснение", sys, text, null, false, null);
        } else if (action == ACTION_REPLY) {
            String sys = "Придумай 1-2 естественных, уместных варианта ответа на сообщение на языке: " + lang + ". Без лишних пояснений, чтобы можно было сразу отправить.";
            showResultSheet(chatActivity, "Вариант ответа", sys, text, null, true, null);
        } else if (action == ACTION_TRANSCRIBE) {
            String sys = "Сделай точную дословную расшифровку аудио/видео с правильной пунктуацией. Верни только текст речи без вступлений и markdown.";
            showMediaActionSheet(chatActivity, "Расшифровка", msg, sys, "Расшифруй речь дословно.", result -> {
                if (msg != null && msg.messageOwner != null && !TextUtils.isEmpty(result)) {
                    TranscribeButton.openVideoTranscription(msg);
                    TranscribeButton.finishTranscription(msg, 0, result);
                }
            });
        } else if (action == ACTION_VOICE_SUMMARY) {
            String sys = "Прослушай сообщение и напиши краткую суть (ключевые мысли, договоренности, задачи) на языке: " + lang + ".";
            showMediaActionSheet(chatActivity, "Суть голосового", msg, sys, "Сделай краткое резюме этого сообщения.", null);
        } else if (action == ACTION_DESCRIBE_IMAGE) {
            String sys = "Опиши изображение и точно извлеки весь читаемый текст (OCR), если он есть. Язык описания: " + lang + ".";
            String prompt = TextUtils.isEmpty(text) ? "Опиши изображение и выпиши текст с него." : "Опиши изображение и выпиши текст. Подпись к фото: " + text;
            showMediaActionSheet(chatActivity, "Анализ фото", msg, sys, prompt, null);
        }
    }

    public static void showChatSummary(ChatActivity chatActivity) {
        if (chatActivity == null || chatActivity.getParentActivity() == null) {
            return;
        }
        if (!XenogramAiConfig.hasActiveApiKey()) {
            showNeedKeyDialog(chatActivity);
            return;
        }
        StringBuilder transcript = new StringBuilder();
        ArrayList<String> lines = new ArrayList<>();
        int account = chatActivity.getCurrentAccount();
        MessagesController mc = MessagesController.getInstance(account);

        if (chatActivity.messages != null) {
            for (int i = 0; i < chatActivity.messages.size() && lines.size() < 40; i++) {
                MessageObject m = chatActivity.messages.get(i);
                if (m == null || m.isSponsored() || m.messageOwner == null || m.messageOwner.action != null) {
                    continue;
                }
                String body = extractMessageText(m, null);
                if (TextUtils.isEmpty(body)) {
                    continue;
                }
                if (body.length() > 400) {
                    body = body.substring(0, 397) + "...";
                }
                String sender = resolveSenderName(mc, m);
                lines.add(sender + ": " + body);
            }
        }
        if (lines.isEmpty()) {
            BulletinFactory.of(chatActivity).createSimpleBulletin(R.raw.chats_infotip, "Нет текстовых сообщений для сводки").show();
            return;
        }
        Collections.reverse(lines);
        for (String line : lines) {
            if (transcript.length() + line.length() > 12000) {
                break;
            }
            transcript.append(line).append("\n");
        }

        String lang = XenogramAiConfig.getTargetLanguage();
        String sys = "Ты ассистент Telegram. Сделай структурированную сводку последних сообщений чата на языке: " + lang
                + ". Укажи главные темы, принятые решения и важные детали. Коротко и понятно.";
        showResultSheet(chatActivity, "Сводка чата (" + lines.size() + " соо.)", sys, transcript.toString(), null, false, null);
    }

    private static String resolveSenderName(MessagesController mc, MessageObject msg) {
        try {
            long fromId = msg.getFromChatId();
            if (DialogObject.isUserDialog(fromId)) {
                TLRPC.User u = mc.getUser(fromId);
                if (u != null) {
                    String n = UserObject.getUserName(u);
                    if (!TextUtils.isEmpty(n)) return n;
                }
            } else {
                TLRPC.Chat c = mc.getChat(-fromId);
                if (c != null && !TextUtils.isEmpty(c.title)) {
                    return c.title;
                }
            }
        } catch (Exception ignore) {
        }
        return msg.isOut() ? "Вы" : "Участник";
    }

    public static void transcribeVoiceInline(int account, MessageObject messageObject, Runnable onDone) {
        if (messageObject == null || messageObject.messageOwner == null) {
            if (onDone != null) onDone.run();
            return;
        }
        if (!XenogramAiConfig.hasActiveApiKey()) {
            notifyTranscriptionFailed(account, messageObject, "Добавьте API-ключ в Настройки -> Xenogram -> ИИ");
            if (onDone != null) onDone.run();
            return;
        }
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                File file = ensureMediaFileDownloaded(account, messageObject, 22000);
                boolean isRound = messageObject.isRoundVideo();
                XenogramAiClient.MediaPart part = XenogramAiClient.encodeAudioOrVideoFile(file, isRound);
                List<XenogramAiClient.MediaPart> parts = Collections.singletonList(part);
                String sys = "Сделай точную дословную расшифровку речи с правильной пунктуацией. Верни только текст без комментариев и markdown.";
                XenogramAiClient.generate(sys, "Расшифруй аудио.", parts, true, new XenogramAiClient.Callback<String>() {
                    @Override
                    public void onSuccess(String result) {
                        TranscribeButton.openVideoTranscription(messageObject);
                        TranscribeButton.finishTranscription(messageObject, 0, result);
                        if (onDone != null) onDone.run();
                    }

                    @Override
                    public void onError(String error) {
                        notifyTranscriptionFailed(account, messageObject, error);
                        if (onDone != null) onDone.run();
                    }
                });
            } catch (Exception e) {
                String msg = e.getMessage() != null ? e.getMessage() : "Не удалось расшифровать аудио";
                notifyTranscriptionFailed(account, messageObject, msg);
                if (onDone != null) onDone.run();
            }
        });
    }

    private static void notifyTranscriptionFailed(int account, MessageObject msg, String error) {
        AndroidUtilities.runOnUIThread(() -> {
            try {
                if (msg != null && msg.messageOwner != null) {
                    msg.messageOwner.voiceTranscriptionOpen = false;
                    msg.messageOwner.voiceTranscriptionFinal = false;
                    MessagesStorage.getInstance(account).updateMessageVoiceTranscriptionOpen(msg.getDialogId(), msg.getId(), msg.messageOwner);
                    NotificationCenter.getInstance(account).postNotificationName(NotificationCenter.voiceTranscriptionUpdate, msg, null, null, Boolean.FALSE, Boolean.FALSE);
                }
                BulletinFactory.global().createErrorBulletin(error).show();
            } catch (Exception ignore) {
            }
        });
    }

    private static void showNeedKeyDialog(ChatActivity chatActivity) {
        new AlertDialog.Builder(chatActivity.getParentActivity(), chatActivity.getResourceProvider())
                .setTitle("Xenogram ИИ")
                .setMessage("Сначала добавьте API-ключ Google Gemini или OpenRouter.")
                .setPositiveButton("Открыть настройки", (d, w) -> chatActivity.presentFragment(new XenogramAiSettingsActivity()))
                .setNegativeButton("Отмена", null)
                .show();
    }

    private static void showAskPromptDialog(ChatActivity chatActivity, MessageObject msg, String text) {
        Context context = chatActivity.getParentActivity();
        Theme.ResourcesProvider rp = chatActivity.getResourceProvider();
        AlertDialog.Builder builder = new AlertDialog.Builder(context, rp);
        builder.setTitle("Спросить ИИ о сообщении");

        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(24), dp(8), dp(24), dp(4));

        EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, rp));
        editText.setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, rp),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, rp),
                Theme.getColor(Theme.key_text_RedRegular, rp)
        );
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        editText.setMaxLines(4);
        editText.setHint("Например: проверь факты или перепиши короче");
        box.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        builder.setView(box);

        builder.setPositiveButton("Спросить", (d, w) -> {
            String q = editText.getText().toString().trim();
            if (TextUtils.isEmpty(q)) {
                return;
            }
            String lang = XenogramAiConfig.getTargetLanguage();
            String sys = "Ты полезный ассистент Telegram. Отвечай на языке: " + lang + ".";
            if (msg != null && (msg.isVoice() || msg.isRoundVideo() || msg.type == MessageObject.TYPE_PHOTO)) {
                String prompt = TextUtils.isEmpty(text) ? q : (q + "\n\nТекст сообщения:\n" + text);
                showMediaActionSheet(chatActivity, "Ответ ИИ", msg, sys, prompt, null);
            } else {
                String prompt = "Вопрос пользователя: " + q + "\n\nКонтекст сообщения:\n" + text;
                showResultSheet(chatActivity, "Ответ ИИ", sys, prompt, null, false, null);
            }
        });
        builder.setNegativeButton("Отмена", null);
        chatActivity.showDialog(builder.create());
        AndroidUtilities.runOnUIThread(() -> {
            editText.requestFocus();
            AndroidUtilities.showKeyboard(editText);
        }, 120);
    }

    private static void showMediaActionSheet(
            ChatActivity chatActivity,
            String title,
            MessageObject msg,
            String systemPrompt,
            String userPrompt,
            Utilities.Callback<String> onSuccessExtra
    ) {
        Context context = chatActivity.getParentActivity();
        Theme.ResourcesProvider rp = chatActivity.getResourceProvider();
        ResultSheetHolder holder = createResultSheet(chatActivity, context, rp, title, systemPrompt, userPrompt, false, onSuccessExtra);
        holder.setStatus("Подготовка медиафайла...");
        holder.sheet.show();

        final int account = chatActivity.getCurrentAccount();
        Executors.newSingleThreadExecutor().execute(() -> {
            try {
                if (holder.dismissed) return;
                File file = ensureMediaFileDownloaded(account, msg, 25000);
                if (holder.dismissed) return;
                XenogramAiClient.MediaPart part;
                if (msg.type == MessageObject.TYPE_PHOTO) {
                    part = XenogramAiClient.encodeImageFile(file);
                } else {
                    part = XenogramAiClient.encodeAudioOrVideoFile(file, msg.isRoundVideo());
                }
                List<XenogramAiClient.MediaPart> parts = Collections.singletonList(part);
                AndroidUtilities.runOnUIThread(() -> {
                    if (!holder.dismissed) {
                        holder.runRequest(userPrompt, parts);
                    }
                });
            } catch (Exception e) {
                String err = e.getMessage() != null ? e.getMessage() : "Не удалось загрузить медиафайл";
                AndroidUtilities.runOnUIThread(() -> {
                    if (!holder.dismissed) {
                        holder.showError(err);
                    }
                });
            }
        });
    }

    private static File ensureMediaFileDownloaded(int account, MessageObject msg, long timeoutMs) throws Exception {
        if (msg == null || msg.messageOwner == null) {
            throw new IllegalStateException("Сообщение недоступно.");
        }
        FileLoader loader = FileLoader.getInstance(account);
        File file = null;
        if (msg.type == MessageObject.TYPE_PHOTO && msg.photoThumbs != null && !msg.photoThumbs.isEmpty()) {
            TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(msg.photoThumbs, 1280);
            if (size != null) {
                file = loader.getPathToAttach(size, true);
                if (!file.exists() || file.length() == 0) {
                    TLRPC.Photo photo = msg.messageOwner.media != null ? msg.messageOwner.media.photo : null;
                    if (photo != null) {
                        ImageLocation loc = ImageLocation.getForPhoto(size, photo);
                        loader.loadFile(loc, msg, null, FileLoader.PRIORITY_HIGH, 0);
                    }
                }
            }
        } else {
            file = loader.getPathToMessage(msg.messageOwner);
            if (file == null || !file.exists() || file.length() == 0) {
                TLRPC.Document doc = msg.getDocument();
                if (doc != null) {
                    loader.loadFile(doc, msg, FileLoader.PRIORITY_HIGH, 0);
                }
            }
        }

        long deadline = System.currentTimeMillis() + timeoutMs;
        while (System.currentTimeMillis() < deadline) {
            if (file != null && file.exists() && file.length() > 0) {
                return file;
            }
            Thread.sleep(350);
            if (msg.type == MessageObject.TYPE_PHOTO && msg.photoThumbs != null && !msg.photoThumbs.isEmpty()) {
                TLRPC.PhotoSize size = FileLoader.getClosestPhotoSizeWithSize(msg.photoThumbs, 1280);
                if (size != null) {
                    file = loader.getPathToAttach(size, true);
                }
            } else {
                file = loader.getPathToMessage(msg.messageOwner);
            }
        }
        throw new IllegalStateException("Медиафайл не успел загрузиться. Нажмите на него в чате и попробуйте снова.");
    }

    public static void showResultSheet(
            ChatActivity chatActivity,
            String title,
            String systemPrompt,
            String userPrompt,
            List<XenogramAiClient.MediaPart> mediaParts,
            boolean emphasizePaste,
            Utilities.Callback<String> onSuccessExtra
    ) {
        Context context = chatActivity.getParentActivity();
        if (context == null) {
            return;
        }
        ResultSheetHolder holder = createResultSheet(chatActivity, context, chatActivity.getResourceProvider(), title, systemPrompt, userPrompt, emphasizePaste, onSuccessExtra);
        holder.sheet.show();
        holder.runRequest(userPrompt, mediaParts);
    }

    private static class ResultSheetHolder {
        BottomSheet sheet;
        RadialProgressView progressView;
        TextView statusView;
        TextView resultView;
        TextView pasteBtn;
        TextView copyBtn;
        TextView settingsBtn;
        EditTextBoldCursor followUpInput;
        String lastResult = "";
        String lastPrompt = "";
        String systemPrompt = "";
        XenogramAiClient.CancelHandle cancelHandle;
        boolean dismissed = false;
        Utilities.Callback<String> onSuccessExtra;
        ChatActivity chatActivity;

        void setStatus(String text) {
            progressView.setVisibility(View.VISIBLE);
            statusView.setVisibility(View.VISIBLE);
            statusView.setText(text);
            statusView.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, chatActivity.getResourceProvider()));
            resultView.setVisibility(View.GONE);
            copyBtn.setEnabled(false);
            copyBtn.setAlpha(0.45f);
            pasteBtn.setEnabled(false);
            pasteBtn.setAlpha(0.45f);
        }

        void showError(String error) {
            progressView.setVisibility(View.GONE);
            statusView.setVisibility(View.VISIBLE);
            statusView.setText(error);
            statusView.setTextColor(Theme.getColor(Theme.key_text_RedRegular, chatActivity.getResourceProvider()));
            resultView.setVisibility(View.GONE);
            settingsBtn.setVisibility(View.VISIBLE);
        }

        void showResult(String text) {
            lastResult = text;
            progressView.setVisibility(View.GONE);
            statusView.setVisibility(View.GONE);
            resultView.setVisibility(View.VISIBLE);
            resultView.setText(formatSimpleMarkdown(text));
            copyBtn.setEnabled(true);
            copyBtn.setAlpha(1f);
            pasteBtn.setEnabled(true);
            pasteBtn.setAlpha(1f);
            if (onSuccessExtra != null) {
                onSuccessExtra.run(text);
            }
        }

        void runRequest(String prompt, List<XenogramAiClient.MediaPart> parts) {
            if (cancelHandle != null) {
                cancelHandle.cancel();
            }
            lastPrompt = prompt;
            setStatus("Запрос к " + XenogramAiConfig.getActiveProviderLabel() + "...");
            cancelHandle = XenogramAiClient.generate(systemPrompt, prompt, parts, true, new XenogramAiClient.Callback<String>() {
                @Override
                public void onSuccess(String result) {
                    if (!dismissed) {
                        showResult(result);
                    }
                }

                @Override
                public void onError(String error) {
                    if (!dismissed) {
                        showError(error);
                    }
                }
            });
        }
    }

    private static ResultSheetHolder createResultSheet(
            ChatActivity chatActivity,
            Context context,
            Theme.ResourcesProvider rp,
            String title,
            String systemPrompt,
            String initialPrompt,
            boolean emphasizePaste,
            Utilities.Callback<String> onSuccessExtra
    ) {
        ResultSheetHolder holder = new ResultSheetHolder();
        holder.chatActivity = chatActivity;
        holder.systemPrompt = systemPrompt;
        holder.lastPrompt = initialPrompt;
        holder.onSuccessExtra = onSuccessExtra;

        BottomSheet sheet = new BottomSheet(context, true, rp);
        sheet.fixNavigationBar();
        sheet.setApplyTopPadding(false);
        sheet.setApplyBottomPadding(false);
        holder.sheet = sheet;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(14));

        // Header
        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView titleView = new TextView(context);
        titleView.setText(title);
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        header.addView(titleView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        TextView badge = new TextView(context);
        badge.setText(XenogramAiConfig.getActiveSummaryLine());
        badge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        badge.setSingleLine(true);
        badge.setEllipsize(TextUtils.TruncateAt.END);
        badge.setMaxWidth(dp(165));
        int blue = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, rp);
        badge.setTextColor(blue);
        GradientDrawable badgeBg = new GradientDrawable();
        badgeBg.setCornerRadius(dp(10));
        badgeBg.setColor(Color.argb(26, Color.red(blue), Color.green(blue), Color.blue(blue)));
        badge.setBackground(badgeBg);
        badge.setPadding(dp(8), dp(3), dp(8), dp(3));
        badge.setOnClickListener(v -> {
            sheet.dismiss();
            chatActivity.presentFragment(new XenogramAiSettingsActivity());
        });
        header.addView(badge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 8, 0, 0, 0));
        root.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        // Body ScrollView
        ScrollView scrollView = new ScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = (int) (AndroidUtilities.displaySize.y * 0.48f);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        LinearLayout body = new LinearLayout(context);
        body.setOrientation(LinearLayout.VERTICAL);
        body.setPadding(0, dp(4), 0, dp(8));

        LinearLayout loadingRow = new LinearLayout(context);
        loadingRow.setOrientation(LinearLayout.HORIZONTAL);
        loadingRow.setGravity(Gravity.CENTER_VERTICAL);

        RadialProgressView progress = new RadialProgressView(context, rp);
        progress.setSize(dp(22));
        progress.setProgressColor(Theme.getColor(Theme.key_featuredStickers_addButton, rp));
        loadingRow.addView(progress, LayoutHelper.createLinear(28, 28, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));
        holder.progressView = progress;

        TextView status = new TextView(context);
        status.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        status.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
        loadingRow.addView(status, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));
        holder.statusView = status;
        body.addView(loadingRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 6, 0, 6));

        TextView resultView = new TextView(context);
        resultView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        resultView.setLineSpacing(dp(2), 1.05f);
        resultView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        resultView.setTextIsSelectable(true);
        resultView.setVisibility(View.GONE);
        body.addView(resultView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        holder.resultView = resultView;

        scrollView.addView(body);
        root.addView(scrollView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Follow-up input row
        LinearLayout followRow = new LinearLayout(context);
        followRow.setOrientation(LinearLayout.HORIZONTAL);
        followRow.setGravity(Gravity.CENTER_VERTICAL);
        GradientDrawable inputBg = new GradientDrawable();
        inputBg.setCornerRadius(dp(18));
        int gray = Theme.getColor(Theme.key_dialogTextGray2, rp);
        inputBg.setColor(Color.argb(22, Color.red(gray), Color.green(gray), Color.blue(gray)));
        followRow.setBackground(inputBg);
        followRow.setPadding(dp(12), dp(2), dp(6), dp(2));

        EditTextBoldCursor followInput = new EditTextBoldCursor(context);
        followInput.setBackground(null);
        followInput.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        followInput.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        followInput.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, rp));
        followInput.setHint("Уточнить у ИИ...");
        followInput.setSingleLine(true);
        followInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        followRow.addView(followInput, LayoutHelper.createLinear(0, 36, 1f, Gravity.CENTER_VERTICAL));
        holder.followUpInput = followInput;

        ImageView sendFollow = new ImageView(context);
        sendFollow.setImageResource(R.drawable.msg_send);
        sendFollow.setScaleType(ImageView.ScaleType.CENTER);
        sendFollow.setColorFilter(new PorterDuffColorFilter(Theme.getColor(Theme.key_featuredStickers_addButton, rp), PorterDuff.Mode.SRC_IN));
        sendFollow.setOnClickListener(v -> {
            String q = followInput.getText().toString().trim();
            if (TextUtils.isEmpty(q)) return;
            followInput.setText("");
            AndroidUtilities.hideKeyboard(followInput);
            String combined = "Исходный контекст:\n" + holder.lastPrompt
                    + (TextUtils.isEmpty(holder.lastResult) ? "" : "\n\nПредыдущий ответ:\n" + holder.lastResult)
                    + "\n\nУточнение пользователя: " + q;
            holder.runRequest(combined, null);
        });
        followRow.addView(sendFollow, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL));
        root.addView(followRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 10, 0, 12));

        // Action buttons row
        LinearLayout actionsRow = new LinearLayout(context);
        actionsRow.setOrientation(LinearLayout.HORIZONTAL);
        actionsRow.setGravity(Gravity.CENTER_VERTICAL);

        TextView copyBtn = makeSheetButton(context, rp, "Копировать", !emphasizePaste);
        copyBtn.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(holder.lastResult)) {
                AndroidUtilities.addToClipboard(holder.lastResult);
                BulletinFactory.of(chatActivity).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
            }
        });
        holder.copyBtn = copyBtn;
        actionsRow.addView(copyBtn, LayoutHelper.createLinear(0, 40, 1f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

        TextView pasteBtn = makeSheetButton(context, rp, "В поле ввода", emphasizePaste);
        pasteBtn.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(holder.lastResult) && chatActivity.getChatActivityEnterView() != null) {
                chatActivity.getChatActivityEnterView().setFieldText(holder.lastResult);
                sheet.dismiss();
            }
        });
        holder.pasteBtn = pasteBtn;
        actionsRow.addView(pasteBtn, LayoutHelper.createLinear(0, 40, 1f, Gravity.CENTER_VERTICAL, 0, 0, 0, 0));
        root.addView(actionsRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        TextView settingsBtn = makeSheetButton(context, rp, "Открыть настройки ИИ", false);
        settingsBtn.setVisibility(View.GONE);
        settingsBtn.setOnClickListener(v -> {
            sheet.dismiss();
            chatActivity.presentFragment(new XenogramAiSettingsActivity());
        });
        holder.settingsBtn = settingsBtn;
        root.addView(settingsBtn, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, 0, 8, 0, 0));

        sheet.setCustomView(root);
        sheet.setOnDismissListener(d -> {
            holder.dismissed = true;
            if (holder.cancelHandle != null) {
                holder.cancelHandle.cancel();
                holder.cancelHandle = null;
            }
        });
        return holder;
    }

    public static void showComposerRewriteSheet(ChatActivity chatActivity, ChatActivityEnterView enterView) {
        if (chatActivity == null || enterView == null || chatActivity.getParentActivity() == null) {
            return;
        }
        CharSequence raw = enterView.getFieldText();
        String original = raw == null ? "" : raw.toString().trim();
        if (TextUtils.isEmpty(original)) {
            return;
        }
        if (!XenogramAiConfig.hasActiveApiKey()) {
            showNeedKeyDialog(chatActivity);
            return;
        }

        Context context = chatActivity.getParentActivity();
        Theme.ResourcesProvider rp = chatActivity.getResourceProvider();
        BottomSheet sheet = new BottomSheet(context, true, rp);
        sheet.fixNavigationBar();
        sheet.setApplyTopPadding(false);
        sheet.setApplyBottomPadding(false);

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(14), dp(18), dp(14));

        TextView titleView = new TextView(context);
        titleView.setText("Редактор текста ИИ");
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        root.addView(titleView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 8));

        HorizontalScrollView chipScroll = new HorizontalScrollView(context);
        chipScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout chipRow = new LinearLayout(context);
        chipRow.setOrientation(LinearLayout.HORIZONTAL);
        chipScroll.addView(chipRow);
        root.addView(chipScroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 10));

        RadialProgressView progress = new RadialProgressView(context, rp);
        progress.setSize(dp(22));
        progress.setProgressColor(Theme.getColor(Theme.key_featuredStickers_addButton, rp));
        progress.setVisibility(View.GONE);
        root.addView(progress, LayoutHelper.createLinear(28, 28, Gravity.CENTER_HORIZONTAL, 0, 6, 0, 6));

        ScrollView scroll = new ScrollView(context) {
            @Override
            protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
                int maxH = (int) (AndroidUtilities.displaySize.y * 0.36f);
                super.onMeasure(widthMeasureSpec, MeasureSpec.makeMeasureSpec(maxH, MeasureSpec.AT_MOST));
            }
        };
        TextView preview = new TextView(context);
        preview.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        preview.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        preview.setText(original);
        preview.setTextIsSelectable(true);
        scroll.addView(preview);
        root.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 12));

        final String[] currentResult = {original};
        final XenogramAiClient.CancelHandle[] active = {null};
        final boolean[] closed = {false};

        TextView replaceBtn = makeSheetButton(context, rp, "Заменить текст", true);
        replaceBtn.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(currentResult[0])) {
                enterView.setFieldText(currentResult[0]);
                sheet.dismiss();
            }
        });

        TextView copyBtn = makeSheetButton(context, rp, "Копировать", false);
        copyBtn.setOnClickListener(v -> {
            if (!TextUtils.isEmpty(currentResult[0])) {
                AndroidUtilities.addToClipboard(currentResult[0]);
                BulletinFactory.of(chatActivity).createCopyBulletin(LocaleController.getString(R.string.TextCopied)).show();
            }
        });

        String[][] presets = {
                {"Исправить", "Исправь орфографию и пунктуацию, сохранив стиль автора."},
                {"Короче", "Сократи текст, сохранив главный смысл."},
                {"Стиль", "Перепиши текст грамотнее, чище и естественнее."},
                {"Деловой", "Перепиши в вежливом деловом стиле."},
                {"Дружелюбно", "Сделай тон более теплым и дружелюбным."},
                {"На English", "Переведи этот текст на естественный английский язык."},
                {"На Русский", "Переведи этот текст на естественный русский язык."}
        };

        for (String[] preset : presets) {
            TextView chip = new TextView(context);
            chip.setText(preset[0]);
            chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
            chip.setTypeface(AndroidUtilities.bold());
            int accent = Theme.getColor(Theme.key_featuredStickers_addButton, rp);
            GradientDrawable bg = new GradientDrawable();
            bg.setCornerRadius(dp(16));
            bg.setColor(Color.argb(26, Color.red(accent), Color.green(accent), Color.blue(accent)));
            chip.setBackground(bg);
            chip.setTextColor(accent);
            chip.setPadding(dp(12), dp(6), dp(12), dp(6));
            chip.setOnClickListener(v -> {
                if (active[0] != null) active[0].cancel();
                progress.setVisibility(View.VISIBLE);
                preview.setTextColor(Theme.getColor(Theme.key_dialogTextGray2, rp));
                preview.setText("Обработка...");
                String sys = "Ты редактор текста. " + preset[1] + " Верни только готовый текст без кавычек и комментариев.";
                active[0] = XenogramAiClient.generate(sys, original, null, false, new XenogramAiClient.Callback<String>() {
                    @Override
                    public void onSuccess(String result) {
                        if (closed[0]) return;
                        progress.setVisibility(View.GONE);
                        currentResult[0] = result;
                        preview.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
                        preview.setText(result);
                    }

                    @Override
                    public void onError(String error) {
                        if (closed[0]) return;
                        progress.setVisibility(View.GONE);
                        preview.setTextColor(Theme.getColor(Theme.key_text_RedRegular, rp));
                        preview.setText(error);
                    }
                });
            });
            chipRow.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));
        }

        LinearLayout btnRow = new LinearLayout(context);
        btnRow.setOrientation(LinearLayout.HORIZONTAL);
        btnRow.addView(copyBtn, LayoutHelper.createLinear(0, 40, 1f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));
        btnRow.addView(replaceBtn, LayoutHelper.createLinear(0, 40, 1f, Gravity.CENTER_VERTICAL));
        root.addView(btnRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        sheet.setCustomView(root);
        sheet.setOnDismissListener(d -> {
            closed[0] = true;
            if (active[0] != null) active[0].cancel();
        });
        sheet.show();
    }

    private static TextView makeSheetButton(Context context, Theme.ResourcesProvider rp, String text, boolean primary) {
        TextView btn = new TextView(context);
        btn.setText(text);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        btn.setTypeface(AndroidUtilities.bold());
        btn.setGravity(Gravity.CENTER);
        btn.setSingleLine(true);
        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, rp);
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(12));
        if (primary) {
            bg.setColor(accent);
            btn.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, rp));
        } else {
            int gray = Theme.getColor(Theme.key_dialogTextGray2, rp);
            bg.setColor(Color.argb(24, Color.red(gray), Color.green(gray), Color.blue(gray)));
            btn.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, rp));
        }
        btn.setBackground(bg);
        return btn;
    }

    private static CharSequence formatSimpleMarkdown(String raw) {
        if (TextUtils.isEmpty(raw)) {
            return "";
        }
        SpannableStringBuilder sb = new SpannableStringBuilder(raw);
        Matcher bold = BOLD_PATTERN.matcher(sb);
        int offset = 0;
        while (bold.find()) {
            int start = bold.start() - offset;
            int end = bold.end() - offset;
            String inner = bold.group(1);
            if (start >= 0 && end <= sb.length() && inner != null) {
                sb.replace(start, end, inner);
                sb.setSpan(new StyleSpan(Typeface.BOLD), start, start + inner.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                offset += 4;
            }
        }
        Matcher code = CODE_PATTERN.matcher(sb);
        offset = 0;
        while (code.find()) {
            int start = code.start() - offset;
            int end = code.end() - offset;
            String inner = code.group(1);
            if (start >= 0 && end <= sb.length() && inner != null) {
                sb.replace(start, end, inner);
                sb.setSpan(new TypefaceSpan("monospace"), start, start + inner.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                offset += 2;
            }
        }
        return sb;
    }
}
