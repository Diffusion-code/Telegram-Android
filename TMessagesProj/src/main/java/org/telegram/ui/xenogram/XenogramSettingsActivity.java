package org.telegram.ui.xenogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.text.InputType;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.NotificationCenter;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Cells.AppIconsSelectorCell;
import org.telegram.ui.Cells.TextCheckCell;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.EditTextBoldCursor;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;

import java.util.ArrayList;

public class XenogramSettingsActivity extends UniversalFragment {

    private static final int ID_HEADER_TITLE = 1;
    private static final int ID_HIDE_STORIES = 2;
    private static final int ID_AI_SETTINGS = 3;
    private static final int ID_ICON_PICKER = 10;

    private AppIconsSelectorCell iconsSelectorCell;

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return "Xenogram";
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        iconsSelectorCell = new AppIconsSelectorCell(context, this, currentAccount);
        super.createView(context);
        simpleActionBar.setTitle("Xenogram");
        contentView.setBackground(null);

        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.adapter.setApplyBackground(false);
        return fragmentView;
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        items.add(UItem.asHeader("Иконка приложения"));
        if (iconsSelectorCell != null) {
            items.add(UItem.asCustom(ID_ICON_PICKER, iconsSelectorCell));
        }
        items.add(UItem.asShadow("Все 8 прозрачных иконок Xenogram разблокированы без Premium."));

        items.add(UItem.asHeader("Внешний вид"));
        items.add(UItem.asButton(ID_HEADER_TITLE, "Заголовок в шапке", XenogramConfig.getHeaderTitle()));
        items.add(UItem.asCheck(ID_HIDE_STORIES, "Скрыть Stories в шапке").setChecked(XenogramConfig.isHideStories()));
        items.add(UItem.asShadow("Заголовок и скрытие Stories применяются сразу при возврате на экран чатов."));

        items.add(UItem.asHeader("ИИ-модуль"));
        items.add(UItem.asButton(ID_AI_SETTINGS, "ИИ-ассистент (Gemini / OpenRouter)", XenogramAiConfig.getActiveSummaryLine()));
        items.add(UItem.asShadow("Xenogram · Xe 54 · v0.3"));
    }

    @Override
    public void onResume() {
        super.onResume();
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_HEADER_TITLE) {
            showHeaderTitleDialog();
        } else if (item.id == ID_HIDE_STORIES) {
            boolean next = !XenogramConfig.isHideStories();
            XenogramConfig.setHideStories(next);
            if (view instanceof TextCheckCell) {
                ((TextCheckCell) view).setChecked(next);
            }
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        } else if (item.id == ID_AI_SETTINGS) {
            presentFragment(new XenogramAiSettingsActivity());
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        return false;
    }

    private void showHeaderTitleDialog() {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        AlertDialog.Builder builder = new AlertDialog.Builder(context, getResourceProvider());
        builder.setTitle("Заголовок в шапке");

        LinearLayout container = new LinearLayout(context);
        container.setOrientation(LinearLayout.VERTICAL);
        container.setPadding(dp(24), dp(8), dp(24), dp(4));

        EditTextBoldCursor editText = new EditTextBoldCursor(context);
        editText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 16);
        editText.setTextColor(Theme.getColor(Theme.key_dialogTextBlack, getResourceProvider()));
        editText.setHintTextColor(Theme.getColor(Theme.key_dialogTextHint, getResourceProvider()));
        editText.setLineColors(
                Theme.getColor(Theme.key_windowBackgroundWhiteInputField, getResourceProvider()),
                Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, getResourceProvider()),
                Theme.getColor(Theme.key_text_RedRegular, getResourceProvider())
        );
        editText.setSingleLine(true);
        editText.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        editText.setHint(XenogramConfig.DEFAULT_HEADER_TITLE);
        editText.setText(XenogramConfig.getHeaderTitle());
        editText.setSelection(editText.length());
        editText.setCursorColor(Theme.getColor(Theme.key_windowBackgroundWhiteInputFieldActivated, getResourceProvider()));
        editText.setCursorSize(dp(20));
        editText.setCursorWidth(1.5f);
        container.addView(editText, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 36, Gravity.TOP));
        builder.setView(container);

        builder.setPositiveButton("Сохранить", (d, w) -> {
            XenogramConfig.setHeaderTitle(editText.getText().toString());
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.mainUserInfoChanged);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
            }
        });
        builder.setNeutralButton("Сбросить", (d, w) -> {
            XenogramConfig.setHeaderTitle(XenogramConfig.DEFAULT_HEADER_TITLE);
            NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.mainUserInfoChanged);
            if (listView != null && listView.adapter != null) {
                listView.adapter.update(true);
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
}
