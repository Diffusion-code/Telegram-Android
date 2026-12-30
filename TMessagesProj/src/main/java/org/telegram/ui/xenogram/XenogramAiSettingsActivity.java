package org.telegram.ui.xenogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.text.InputType;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

public class XenogramAiSettingsActivity extends UniversalFragment {

    private static final int ID_PROVIDER_GEMINI = 1;
    private static final int ID_PROVIDER_OPENROUTER = 2;
    private static final int ID_KEY_GEMINI = 10;
    private static final int ID_KEY_OPENROUTER = 11;
    private static final int ID_TEST_CONNECTION = 12;
    private static final int ID_PICK_MODEL = 20;
    private static final int ID_PICK_AUDIO_MODEL = 21;
    private static final int ID_REASONING_LEVEL = 22;
    private static final int ID_TARGET_LANG = 23;
    private static final int ID_VOICE_TRANSCRIBE = 30;
    private static final int ID_CUSTOM_PROMPT = 31;

    private boolean testing = false;
    private XenogramAiClient.CancelHandle testHandle;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return "ИИ-ассистент";
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        super.createView(context);
        simpleActionBar.setTitle("ИИ-ассистент");
        contentView.setBackground(null);

        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.adapter.setApplyBackground(false);
        return fragmentView;
    }

    @Override
    public void onResume() {
        super.onResume();
        refreshList();
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (testHandle != null) {
            testHandle.cancel();
            testHandle = null;
        }
    }

    private void refreshList() {
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        String provider = XenogramAiConfig.getProvider();
        boolean isOpenRouter = XenogramAiConfig.PROVIDER_OPENROUTER.equals(provider);

        items.add(UItem.asHeader("Провайдер"));
        items.add(UItem.asRadio(ID_PROVIDER_GEMINI, "Google Gemini API", XenogramAiConfig.hasGeminiKey() ? "Ключ задан" : "Нет ключа")
                .setChecked(!isOpenRouter));
        items.add(UItem.asRadio(ID_PROVIDER_OPENROUTER, "OpenRouter (300+ моделей)", XenogramAiConfig.hasOpenRouterKey() ? "Ключ задан" : "Нет ключа")
                .setChecked(isOpenRouter));
        items.add(UItem.asShadow("Если заданы оба ключа, OpenRouter автоматически использует Gemini для расшифровки голосовых, когда выбранная модель без поддержки аудио."));

        items.add(UItem.asHeader("API-ключи"));
        items.add(UItem.asButton(ID_KEY_GEMINI, "Ключ Gemini API", XenogramAiConfig.maskKey(XenogramAiConfig.getGeminiApiKey())));
        items.add(UItem.asButton(ID_KEY_OPENROUTER, "Ключ OpenRouter API", XenogramAiConfig.maskKey(XenogramAiConfig.getOpenRouterApiKey())));
        items.add(UItem.asButton(ID_TEST_CONNECTION, "Проверить подключение", testing ? "Проверка..." : "Тест"));
        items.add(UItem.asShadow("Ключи хранятся только локально на устройстве и не передаются третьим лицам."));

        items.add(UItem.asHeader("Модель и размышления"));
        String modelSummary;
        if (isOpenRouter) {
            String price = XenogramAiConfig.getOpenRouterModelPriceBadge();
            modelSummary = XenogramAiConfig.getOpenRouterModelName() + (TextUtils.isEmpty(price) ? "" : " · " + price);
        } else {
            modelSummary = XenogramAiConfig.getGeminiModelName();
        }
        items.add(UItem.asButton(ID_PICK_MODEL, R.drawable.msg_search, "Выбор модели (" + XenogramAiConfig.getActiveProviderLabel() + ")", modelSummary));
        if (isOpenRouter) {
            items.add(UItem.asButton(ID_PICK_AUDIO_MODEL, R.drawable.msg_premium_voice, "Найти аудио-модель", XenogramAiConfig.isOpenRouterModelAudio() ? "Поддерживает" : "Выбрать"));
        }
        items.add(UItem.asButton(ID_REASONING_LEVEL, "Уровень размышлений", XenogramAiConfig.getReasoningLevelLabel(XenogramAiConfig.getReasoningLevel())));
        items.add(UItem.asButton(ID_TARGET_LANG, "Язык перевода и ответов", XenogramAiConfig.getTargetLanguage()));
        String reasoningHint = XenogramAiConfig.isActiveModelReasoningSupported()
                ? "Выбранная модель поддерживает размышления (" + (isOpenRouter ? "reasoning.effort" : "thinking_level") + ")."
                : "Выбранная модель без флага размышлений — параметр будет пропущен автоматически.";
        items.add(UItem.asShadow(reasoningHint));

        items.add(UItem.asHeader("Функции в чатах (без Premium)"));
        items.add(UItem.asCheck(ID_VOICE_TRANSCRIBE, "ИИ-расшифровка голосовых (кнопка ->A)")
                .setChecked(XenogramAiConfig.isVoiceTranscribeEnabled()));
        String promptPreview = XenogramAiConfig.getCustomSystemPrompt();
        items.add(UItem.asButton(ID_CUSTOM_PROMPT, "Доп. инструкция", TextUtils.isEmpty(promptPreview) ? "Не задана" : promptPreview));
        items.add(UItem.asShadow("Где использовать:\n1. Меню сообщения -> ИИ (перевод, суть, объяснить, ответ, OCR, голос)\n2. Кнопка ->A на голосовом или кружочке\n3. Долгое нажатие на кнопку отправки -> ИИ (Xenogram)\n4. Меню чата (три точки) -> Сводка чата (ИИ)"));
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_PROVIDER_GEMINI) {
            XenogramAiConfig.setProvider(XenogramAiConfig.PROVIDER_GEMINI);
            refreshList();
        } else if (item.id == ID_PROVIDER_OPENROUTER) {
            XenogramAiConfig.setProvider(XenogramAiConfig.PROVIDER_OPENROUTER);
            refreshList();
        } else if (item.id == ID_KEY_GEMINI) {
            showApiKeyDialog(true);
        } else if (item.id == ID_KEY_OPENROUTER) {
            showApiKeyDialog(false);
        } else if (item.id == ID_TEST_CONNECTION) {
            runConnectionTest();
        } else if (item.id == ID_PICK_MODEL) {
            presentFragment(new XenogramModelPickerActivity(XenogramAiConfig.getProvider(), XenogramModelPickerActivity.FILTER_ALL));
        } else if (item.id == ID_PICK_AUDIO_MODEL) {
            presentFragment(new XenogramModelPickerActivity(XenogramAiConfig.PROVIDER_OPENROUTER, XenogramModelPickerActivity.FILTER_AUDIO));
        } else if (item.id == ID_REASONING_LEVEL) {
            showReasoningDialog();
        } else if (item.id == ID_TARGET_LANG) {
            showLanguageDialog();
        } else if (item.id == ID_VOICE_TRANSCRIBE) {
            boolean next = !XenogramAiConfig.isVoiceTranscribeEnabled();
            XenogramAiConfig.setVoiceTranscribeEnabled(next);
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(next);
            }
            refreshList();
        } else if (item.id == ID_CUSTOM_PROMPT) {
            showCustomPromptDialog();
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void runConnectionTest() {
        if (testing) {
            return;
        }
        testing = true;
        refreshList();
        testHandle = XenogramAiClient.testConnection(new XenogramAiClient.Callback<String>() {
            @Override
            public void onSuccess(String result) {
                testing = false;
                testHandle = null;
                refreshList();
                BulletinFactory.of(XenogramAiSettingsActivity.this)
                        .createSimpleBulletin(R.raw.chats_infotip, result)
                        .show();
            }

            @Override
            public void onError(String error) {
                testing = false;
                testHandle = null;
                refreshList();
                BulletinFactory.of(XenogramAiSettingsActivity.this)
                        .createErrorBulletin(error)
                        .show();
            }
        });
    }

    private void showApiKeyDialog(boolean gemini) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        String current = gemini ? XenogramAiConfig.getGeminiApiKey() : XenogramAiConfig.getOpenRouterApiKey();
        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle(gemini ? "Ключ Gemini API" : "Ключ OpenRouter API");
        builder.setMessage(gemini
                ? "Получите ключ в Google AI Studio (aistudio.google.com)."
                : "Получите ключ в OpenRouter (openrouter.ai/keys).");

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(8), dp(24), dp(4));

        EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        editText.setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, getResourceProvider()),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, getResourceProvider()),
                Theme.getColor(Theme.key_text_RedRegular, getResourceProvider())
        );
        editText.setSingleLine(true);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
        editText.setHint(gemini ? "AIza..." : "sk-or-v1-...");
        editText.setText(current);
        editText.setSelection(editText.length());
        editText.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, getResourceProvider()));
        editText.setCursorSize(dp(20));
        editText.setCursorWidth(1.5f);
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, Gravity.TOP));
        builder.setView(container);

        builder.setPositiveButton("Сохранить", (d, w) -> {
            String value = editText.getText().toString().trim();
            if (gemini) {
                XenogramAiConfig.setGeminiApiKey(value);
                if (!TextUtils.isEmpty(value) && !XenogramAiConfig.hasOpenRouterKey()) {
                    XenogramAiConfig.setProvider(XenogramAiConfig.PROVIDER_GEMINI);
                }
            } else {
                XenogramAiConfig.setOpenRouterApiKey(value);
                if (!TextUtils.isEmpty(value) && !XenogramAiConfig.hasGeminiKey()) {
                    XenogramAiConfig.setProvider(XenogramAiConfig.PROVIDER_OPENROUTER);
                }
            }
            refreshList();
        });
        builder.setNeutralButton(TextUtils.isEmpty(current) ? "Вставить" : "Очистить", (d, w) -> {
            if (TextUtils.isEmpty(current)) {
                ClipboardManager cm = (ClipboardManager) context.getSystemService(Context.CLIPBOARD_SERVICE);
                if (cm != null && cm.hasPrimaryClip()) {
                    ClipData clip = cm.getPrimaryClip();
                    if (clip != null && clip.getItemCount() > 0 && clip.getItemAt(0).getText() != null) {
                        String pasted = clip.getItemAt(0).getText().toString().trim();
                        if (gemini) {
                            XenogramAiConfig.setGeminiApiKey(pasted);
                        } else {
                            XenogramAiConfig.setOpenRouterApiKey(pasted);
                        }
                        refreshList();
                        BulletinFactory.of(XenogramAiSettingsActivity.this)
                                .createSimpleBulletin(R.raw.chats_infotip, "Ключ вставлен из буфера")
                                .show();
                    }
                }
            } else {
                if (gemini) {
                    XenogramAiConfig.setGeminiApiKey("");
                } else {
                    XenogramAiConfig.setOpenRouterApiKey("");
                }
                refreshList();
            }
        });
        builder.setNegativeButton("Отмена", null);

        AlertDialog dialog = builder.create();
        showDialog(dialog);
        AndroidUtilities.runOnUIThread(() -> {
            editText.requestFocus();
            AndroidUtilities.showKeyboard(editText);
        }, 120);
    }

    private void showReasoningDialog() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final String[] values = {
                XenogramAiConfig.REASONING_AUTO,
                XenogramAiConfig.REASONING_LOW,
                XenogramAiConfig.REASONING_MEDIUM,
                XenogramAiConfig.REASONING_HIGH,
                XenogramAiConfig.REASONING_XHIGH
        };
        final String[] labels = {
                "Авто (по умолчанию модели)",
                "Низкий (low) — быстрее и дешевле",
                "Средний (medium) — баланс",
                "Высокий (high) — глубже",
                "Максимум (xhigh) — для сложных задач"
        };
        new AlertDialog.Builder(context, getResourceProvider())
                .setTitle("Уровень размышлений")
                .setItems(labels, (d, which) -> {
                    XenogramAiConfig.setReasoningLevel(values[which]);
                    refreshList();
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showLanguageDialog() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        final String[] langs = {"Русский", "English", "Українська", "Deutsch", "Français", "Español", "Свой язык..."};
        new AlertDialog.Builder(context, getResourceProvider())
                .setTitle("Язык перевода и ответов")
                .setItems(langs, (d, which) -> {
                    if (which == langs.length - 1) {
                        showCustomLanguageDialog();
                    } else {
                        XenogramAiConfig.setTargetLanguage(langs[which]);
                        refreshList();
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void showCustomLanguageDialog() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle("Свой язык");

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(8), dp(24), dp(4));

        EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        editText.setSingleLine(true);
        editText.setHint("Например: Polski");
        editText.setText(XenogramAiConfig.getTargetLanguage());
        editText.setSelection(editText.length());
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 38, Gravity.TOP));
        builder.setView(container);

        builder.setPositiveButton("Сохранить", (d, w) -> {
            XenogramAiConfig.setTargetLanguage(editText.getText().toString());
            refreshList();
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }

    private void showCustomPromptDialog() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle("Доп. системная инструкция");

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(8), dp(24), dp(4));

        EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        editText.setMinLines(2);
        editText.setMaxLines(6);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setHint("Например: Отвечай максимально коротко и без воды");
        editText.setText(XenogramAiConfig.getCustomSystemPrompt());
        editText.setSelection(editText.length());
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.TOP));
        builder.setView(container);

        builder.setPositiveButton("Сохранить", (d, w) -> {
            XenogramAiConfig.setCustomSystemPrompt(editText.getText().toString());
            refreshList();
        });
        builder.setNeutralButton("Очистить", (d, w) -> {
            XenogramAiConfig.setCustomSystemPrompt("");
            refreshList();
        });
        builder.setNegativeButton("Отмена", null);
        showDialog(builder.create());
    }
}
