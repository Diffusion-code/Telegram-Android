package org.telegram.ui.xenogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Switch;
import android.widget.TextView;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.UserConfig;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

public class XenogramSettingsActivity extends BaseFragment {

    private static final int COLOR_BG = 0xFF0E1014;
    private static final int COLOR_CARD_GLASS = 0xCC171A21;
    private static final int COLOR_CARD_MATTE = 0xFF171A20;
    private static final int COLOR_BORDER = 0x24FFFFFF;
    private static final int COLOR_TEXT = 0xFFF2F4F7;
    private static final int COLOR_TEXT_MUTED = 0xFF98A0AE;

    private LinearLayout topBar;
    private LinearLayout content;
    private TextView msgCountValue;

    private static GradientDrawable rounded(int fill, int strokeColor, float strokeDp, float radiusDp) {
        GradientDrawable gd = new GradientDrawable();
        gd.setColor(fill);
        gd.setCornerRadius(dp(radiusDp));
        if (strokeColor != 0 && strokeDp > 0f) {
            gd.setStroke(Math.max(1, dp(strokeDp)), strokeColor);
        }
        return gd;
    }

    @Override
    public View createView(Context context) {
        if (actionBar != null) {
            actionBar.setAddToContainer(false);
        }
        hasOwnBackground = true;

        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(COLOR_BG);

        // Top bar
        topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(8), dp(8), dp(14), dp(8));
        topBar.setBackgroundColor(0xD9161920);

        FrameLayout backBtn = new FrameLayout(context);
        backBtn.addView(new XenogramBadgeView.IconView(context, XenogramBadgeView.IconView.ICON_BACK, COLOR_TEXT),
                LayoutHelper.createFrame(24, 24, Gravity.CENTER));
        backBtn.setOnClickListener(v -> finishFragment());
        topBar.addView(backBtn, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL, 0, 0, 6, 0));

        TextView headerTitle = new TextView(context);
        headerTitle.setText("Настройки Xenogram");
        headerTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 18);
        headerTitle.setTypeface(AndroidUtilities.bold());
        headerTitle.setTextColor(COLOR_TEXT);
        topBar.addView(headerTitle, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        TextView chip = new TextView(context);
        chip.setText("Xe · 54");
        chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        chip.setTypeface(Typeface.MONOSPACE);
        chip.setTextColor(0xFFD5DAE3);
        chip.setPadding(dp(9), dp(4), dp(9), dp(4));
        chip.setBackground(rounded(0x28FFFFFF, COLOR_BORDER, 1f, 999));
        topBar.addView(chip, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

        root.addView(topBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        View div = new View(context);
        div.setBackgroundColor(COLOR_BORDER);
        root.addView(div, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        ScrollView scroll = new ScrollView(context);
        scroll.setVerticalScrollBarEnabled(false);

        content = new LinearLayout(context);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(14), dp(14), dp(14), dp(28));
        scroll.addView(content, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        ViewCompat.setOnApplyWindowInsetsListener(root, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            int topPad = Math.max(sys.top, AndroidUtilities.statusBarHeight);
            topBar.setPadding(dp(8), dp(8) + topPad, dp(14), dp(8));
            content.setPadding(dp(14), dp(14), dp(14), dp(28) + sys.bottom);
            return insets;
        });

        rebuildContent(context);
        fragmentView = root;
        return root;
    }

    private void rebuildContent(Context context) {
        content.removeAllViews();
        boolean glass = XenogramConfig.isGlassPanels();
        int cardBg = glass ? COLOR_CARD_GLASS : COLOR_CARD_MATTE;

        // Hero card
        LinearLayout hero = new LinearLayout(context);
        hero.setOrientation(LinearLayout.HORIZONTAL);
        hero.setGravity(Gravity.CENTER_VERTICAL);
        hero.setPadding(dp(16), dp(16), dp(16), dp(16));
        hero.setBackground(rounded(cardBg, COLOR_BORDER, 1f, 20));

        XenogramBadgeView badge = new XenogramBadgeView(context);
        hero.addView(badge, LayoutHelper.createLinear(62, 62, Gravity.CENTER_VERTICAL, 0, 0, 14, 0));

        LinearLayout heroText = new LinearLayout(context);
        heroText.setOrientation(LinearLayout.VERTICAL);
        TextView name = new TextView(context);
        name.setText(XenogramConfig.MOD_NAME);
        name.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 21);
        name.setTypeface(AndroidUtilities.bold());
        name.setTextColor(COLOR_TEXT);
        heroText.addView(name);

        TextView ver = new TextView(context);
        ver.setText("Версия " + XenogramConfig.MOD_VERSION + " · arm64-v8a");
        ver.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        ver.setTextColor(COLOR_TEXT_MUTED);
        heroText.addView(ver, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 6));

        boolean activated = UserConfig.getInstance(currentAccount).isClientActivated();
        TextView modePill = new TextView(context);
        modePill.setText(activated ? "Аккаунт подключен" : "Локальный режим · без API ключей");
        modePill.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        modePill.setTextColor(activated ? 0xFFD9F3E0 : 0xFFE3E7EE);
        modePill.setPadding(dp(9), dp(4), dp(9), dp(4));
        modePill.setBackground(rounded(activated ? 0x2629A858 : 0x24FFFFFF, COLOR_BORDER, 1f, 999));
        heroText.addView(modePill, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        hero.addView(heroText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));
        content.addView(hero, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // Section: Chat
        content.addView(sectionHeader(context, "Чат и Избранное"));
        LinearLayout chatCard = makeCard(context, cardBg);
        chatCard.addView(toggleRow(context, "Секунды во времени", "Показывать время в формате HH:mm:ss",
                XenogramConfig.isShowSeconds(), XenogramConfig::setShowSeconds));
        chatCard.addView(divider(context));
        chatCard.addView(toggleRow(context, "Компактные сообщения", "Уменьшить внутренние отступы в пузырях",
                XenogramConfig.isCompactBubbles(), XenogramConfig::setCompactBubbles));
        chatCard.addView(divider(context));
        chatCard.addView(sliderRow(context, "Скругление пузырей", XenogramConfig.getBubbleRadiusDp(), 8, 24, " dp",
                XenogramConfig::setBubbleRadiusDp));
        chatCard.addView(divider(context));
        chatCard.addView(sliderRow(context, "Размер текста", XenogramConfig.getFontScalePercent(), 85, 125, "%",
                XenogramConfig::setFontScalePercent));
        content.addView(chatCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // Section: Visual
        content.addView(sectionHeader(context, "Визуал и экран"));
        LinearLayout visualCard = makeCard(context, cardBg);
        visualCard.addView(toggleRow(context, "Темное стекло", "Полупрозрачные матовые панели и тонкие рамки",
                XenogramConfig.isGlassPanels(), val -> {
                    XenogramConfig.setGlassPanels(val);
                    rebuildContent(context);
                }));
        visualCard.addView(divider(context));
        visualCard.addView(toggleRow(context, "Счетчик FPS", "Живой индикатор частоты экрана (120 Гц)",
                XenogramConfig.isShowFps(), XenogramConfig::setShowFps));
        content.addView(visualCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // Section: Data & Keys
        content.addView(sectionHeader(context, "Локальные данные"));
        LinearLayout dataCard = makeCard(context, cardBg);
        dataCard.addView(actionRow(context, "Открыть локальное Избранное", "Записей: " + XenogramConfig.getLocalMessageCount(),
                v -> presentFragment(new XenogramSavedMessagesActivity()), true));
        dataCard.addView(divider(context));
        dataCard.addView(actionRow(context, "Очистить локальное Избранное", "Удалит все локальные заметки на устройстве",
                v -> new AlertDialog.Builder(getParentActivity())
                        .setTitle("Очистить Избранное?")
                        .setMessage("Все локальные сообщения Xenogram будут удалены с телефона.")
                        .setPositiveButton("Удалить", (d, w) -> {
                            XenogramConfig.clearLocalMessages();
                            if (msgCountValue != null) {
                                msgCountValue.setText("Записей: 0");
                            }
                            Toast.makeText(getParentActivity(), "Очищено", Toast.LENGTH_SHORT).show();
                        })
                        .setNegativeButton("Отмена", null)
                        .show(), false));
        content.addView(dataCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 14));

        // Info note
        LinearLayout infoCard = makeCard(context, cardBg);
        infoCard.setPadding(dp(16), dp(14), dp(16), dp(14));
        TextView infoTitle = new TextView(context);
        infoTitle.setText("Подключение реального аккаунта");
        infoTitle.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13.5f);
        infoTitle.setTypeface(AndroidUtilities.bold());
        infoTitle.setTextColor(COLOR_TEXT);
        infoCard.addView(infoTitle);

        TextView infoBody = new TextView(context);
        infoBody.setText("Настройки Xenogram общие для локального режима и реального входа. Когда появятся личные api_id и api_hash с my.telegram.org, добавь их в GitHub Secrets (TG_APP_ID и TG_APP_HASH) и пересобери APK.");
        infoBody.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        infoBody.setTextColor(COLOR_TEXT_MUTED);
        infoBody.setLineSpacing(dp(2), 1f);
        infoCard.addView(infoBody, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 4, 0, 0));
        content.addView(infoCard, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
    }

    private TextView sectionHeader(Context context, String text) {
        TextView tv = new TextView(context);
        tv.setText(text);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        tv.setTypeface(AndroidUtilities.bold());
        tv.setTextColor(COLOR_TEXT_MUTED);
        tv.setPadding(dp(6), dp(2), dp(6), dp(6));
        return tv;
    }

    private LinearLayout makeCard(Context context, int bg) {
        LinearLayout card = new LinearLayout(context);
        card.setOrientation(LinearLayout.VERTICAL);
        card.setBackground(rounded(bg, COLOR_BORDER, 1f, 18));
        return card;
    }

    private View divider(Context context) {
        View d = new View(context);
        d.setBackgroundColor(0x18FFFFFF);
        d.setLayoutParams(LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1, 16, 0, 16, 0));
        return d;
    }

    private interface BoolConsumer {
        void accept(boolean value);
    }

    private interface IntConsumer {
        void accept(int value);
    }

    private View toggleRow(Context context, String title, String subtitle, boolean initial, BoolConsumer onChange) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(dp(16), dp(12), dp(12), dp(12));

        LinearLayout textCol = new LinearLayout(context);
        textCol.setOrientation(LinearLayout.VERTICAL);
        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        tv.setTextColor(COLOR_TEXT);
        textCol.addView(tv);

        TextView sub = new TextView(context);
        sub.setText(subtitle);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        sub.setTextColor(COLOR_TEXT_MUTED);
        textCol.addView(sub, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        row.addView(textCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 12, 0));

        Switch sw = new Switch(context);
        sw.setChecked(initial);
        sw.setOnCheckedChangeListener((b, isChecked) -> onChange.accept(isChecked));
        row.addView(sw, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        row.setOnClickListener(v -> sw.toggle());
        return row;
    }

    private View sliderRow(Context context, String title, int current, int min, int max, String suffix, IntConsumer onChange) {
        LinearLayout box = new LinearLayout(context);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(16), dp(12), dp(16), dp(12));

        LinearLayout header = new LinearLayout(context);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        tv.setTextColor(COLOR_TEXT);
        header.addView(tv, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f));

        TextView val = new TextView(context);
        val.setText(current + suffix);
        val.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        val.setTypeface(Typeface.MONOSPACE);
        val.setTextColor(0xFFD5DAE3);
        header.addView(val);
        box.addView(header, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 0, 0, 6));

        SeekBar sb = new SeekBar(context);
        sb.setMax(max - min);
        sb.setProgress(current - min);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                int v = min + progress;
                val.setText(v + suffix);
                if (fromUser) {
                    onChange.accept(v);
                }
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
            }
        });
        box.addView(sb, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));
        return box;
    }

    private View actionRow(Context context, String title, String subtitle, View.OnClickListener onClick, boolean isCountRow) {
        LinearLayout row = new LinearLayout(context);
        row.setOrientation(LinearLayout.VERTICAL);
        row.setPadding(dp(16), dp(13), dp(16), dp(13));
        row.setBackground(rounded(Color.TRANSPARENT, 0, 0, 12));

        TextView tv = new TextView(context);
        tv.setText(title);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14.5f);
        tv.setTextColor(COLOR_TEXT);
        row.addView(tv);

        TextView sub = new TextView(context);
        sub.setText(subtitle);
        sub.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        sub.setTextColor(COLOR_TEXT_MUTED);
        if (isCountRow) {
            msgCountValue = sub;
        }
        row.addView(sub, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        row.setOnClickListener(onClick);
        return row;
    }

    @Override
    public void onResume() {
        super.onResume();
        if (msgCountValue != null) {
            msgCountValue.setText("Записей: " + XenogramConfig.getLocalMessageCount());
        }
    }

    @Override
    public boolean isLightStatusBar() {
        return false;
    }

    @Override
    public int getNavigationBarColor() {
        return COLOR_BG;
    }
}
