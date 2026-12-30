package org.telegram.ui.xenogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.Context;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.TextUtils;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.EditText;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.R;
import org.telegram.ui.ActionBar.ActionBar;
import org.telegram.ui.ActionBar.ActionBarMenuItem;
import org.telegram.ui.ActionBar.SimpleActionBarMenu;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.Theme;
import org.telegram.ui.Components.BulletinFactory;
import org.telegram.ui.Components.LayoutHelper;
import org.telegram.ui.Components.RecyclerListView;
import org.telegram.ui.Components.UItem;
import org.telegram.ui.Components.UniversalAdapter;
import org.telegram.ui.Components.UniversalFragment;
import org.telegram.ui.Components.UniversalRecyclerView;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Locale;

public class XenogramModelPickerActivity extends UniversalFragment {

    public static final int FILTER_ALL = 0;
    public static final int FILTER_FREE = 1;
    public static final int FILTER_AUDIO = 2;
    public static final int FILTER_VISION = 3;
    public static final int FILTER_THINKING = 4;

    private static final int SORT_DEFAULT = 0;
    private static final int SORT_CHEAP = 1;
    private static final int SORT_CONTEXT = 2;

    private static final int MENU_REFRESH = 101;
    private static final int ID_FILTER_BAR = 10;
    private static final int ID_STATUS_INFO = 11;
    private static final int ID_EMPTY_STATE = 12;

    private final String provider;
    private final boolean isOpenRouter;
    private int activeFilter;
    private int sortMode = SORT_DEFAULT;
    private String query = "";
    private boolean loading = false;
    private String lastError = null;
    private final ArrayList<XenogramAiModel> allModels = new ArrayList<>();
    private final ArrayList<XenogramAiModel> filteredModels = new ArrayList<>();

    private ActionBarMenuItem searchItem;
    private ActionBarMenuItem refreshItem;
    private LinearLayout filterContainer;
    private LinearLayout filterBarRoot;
    private TextView statusTextView;
    private XenogramAiClient.CancelHandle activeRequest;

    static {
        UItem.UItemFactory.setup(new ModelRowFactory());
    }

    public XenogramModelPickerActivity(String provider, int initialFilter) {
        super();
        this.provider = XenogramAiConfig.PROVIDER_OPENROUTER.equals(provider)
                ? XenogramAiConfig.PROVIDER_OPENROUTER
                : XenogramAiConfig.PROVIDER_GEMINI;
        this.isOpenRouter = XenogramAiConfig.PROVIDER_OPENROUTER.equals(this.provider);
        this.activeFilter = initialFilter;
    }

    @Override
    protected boolean useSimpleActionBar() {
        return true;
    }

    @Override
    protected CharSequence getTitle() {
        return isOpenRouter ? "Модели OpenRouter" : "Модели Gemini";
    }

    @Override
    public View createView(Context context) {
        setHasOwnBackground(true);
        filterBarRoot = buildFilterBar(context);

        super.createView(context);

        simpleActionBar.setTitle(getTitle());
        simpleActionBar.setActionBarMenuOnItemClick(new ActionBar.ActionBarMenuOnItemClick() {
            @Override
            public void onItemClick(int id) {
                if (id == -1) {
                    finishFragment();
                } else if (id == MENU_REFRESH) {
                    loadFromNetwork(true);
                }
            }
        });

        SimpleActionBarMenu menu = simpleActionBar.createMenu();
        searchItem = menu.addItem(0, R.drawable.outline_header_search, getResourceProvider())
                .setIsSearchField(true)
                .setActionBarMenuItemSearchListener(new ActionBarMenuItem.ActionBarMenuItemSearchListener() {
                    @Override
                    public void onSearchExpand() {
                    }

                    @Override
                    public void onSearchCollapse() {
                        query = "";
                        rebuildFilteredList();
                    }

                    @Override
                    public void onTextChanged(EditText editText) {
                        query = editText.getText().toString();
                        rebuildFilteredList();
                    }
                });
        searchItem.setSearchFieldHint(isOpenRouter ? "Название, ID, free, audio, thinking..." : "Название, ID, thinking...");
        searchItem.setContentDescription("Поиск");

        refreshItem = menu.addItem(MENU_REFRESH, R.drawable.msg_retry, getResourceProvider());
        refreshItem.setContentDescription("Обновить каталог");

        contentView.setBackground(null);
        listView.setSections();
        listView.setSectionsDrawBackground(true);
        listView.adapter.setApplyBackground(false);

        ArrayList<XenogramAiModel> cached = XenogramAiClient.loadCachedModels(provider);
        if (!cached.isEmpty()) {
            allModels.clear();
            allModels.addAll(cached);
        }
        rebuildFilteredList();

        if (allModels.isEmpty() || !XenogramAiClient.isCacheFresh(provider)) {
            loadFromNetwork(false);
        }

        return fragmentView;
    }

    @Override
    public void onFragmentDestroy() {
        super.onFragmentDestroy();
        if (activeRequest != null) {
            activeRequest.cancel();
            activeRequest = null;
        }
    }

    private LinearLayout buildFilterBar(Context context) {
        LinearLayout root = new LinearLayout(context);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(0, dp(6), 0, dp(4));

        HorizontalScrollView scroll = new HorizontalScrollView(context);
        scroll.setHorizontalScrollBarEnabled(false);
        scroll.setClipToPadding(false);
        scroll.setPadding(dp(12), dp(2), dp(12), dp(4));

        filterContainer = new LinearLayout(context);
        filterContainer.setOrientation(LinearLayout.HORIZONTAL);
        filterContainer.setGravity(Gravity.CENTER_VERTICAL);
        scroll.addView(filterContainer, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));
        root.addView(scroll, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        statusTextView = new TextView(context);
        statusTextView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        statusTextView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider()));
        statusTextView.setPadding(dp(16), dp(2), dp(16), dp(4));
        root.addView(statusTextView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        rebuildFilterChips(context);
        return root;
    }

    private void rebuildFilterChips(Context context) {
        if (filterContainer == null) {
            return;
        }
        filterContainer.removeAllViews();

        if (isOpenRouter) {
            addChip(context, "Все", activeFilter == FILTER_ALL, () -> {
                activeFilter = FILTER_ALL;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
            addChip(context, "Бесплатные", activeFilter == FILTER_FREE, () -> {
                activeFilter = FILTER_FREE;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
            addChip(context, "Аудио", activeFilter == FILTER_AUDIO, () -> {
                activeFilter = FILTER_AUDIO;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
            addChip(context, "Фото", activeFilter == FILTER_VISION, () -> {
                activeFilter = FILTER_VISION;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
            addChip(context, "Thinking", activeFilter == FILTER_THINKING, () -> {
                activeFilter = FILTER_THINKING;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
        } else {
            addChip(context, "Все", activeFilter == FILTER_ALL, () -> {
                activeFilter = FILTER_ALL;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
            addChip(context, "Thinking", activeFilter == FILTER_THINKING, () -> {
                activeFilter = FILTER_THINKING;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
            addChip(context, "Аудио / Фото", activeFilter == FILTER_AUDIO, () -> {
                activeFilter = FILTER_AUDIO;
                rebuildFilterChips(context);
                rebuildFilteredList();
            });
        }

        String sortLabel;
        if (sortMode == SORT_CHEAP) {
            sortLabel = "Сорт: дешевле";
        } else if (sortMode == SORT_CONTEXT) {
            sortLabel = "Сорт: контекст";
        } else {
            sortLabel = "Сорт: стандарт";
        }
        addChip(context, sortLabel, sortMode != SORT_DEFAULT, () -> {
            if (isOpenRouter) {
                sortMode = (sortMode + 1) % 3;
            } else {
                sortMode = (sortMode == SORT_DEFAULT) ? SORT_CONTEXT : SORT_DEFAULT;
            }
            rebuildFilterChips(context);
            rebuildFilteredList();
        });
    }

    private void addChip(Context context, String label, boolean selected, Runnable onClick) {
        TextView chip = new TextView(context);
        chip.setText(label);
        chip.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 13);
        chip.setTypeface(AndroidUtilities.bold());
        chip.setSingleLine(true);
        chip.setGravity(Gravity.CENTER);
        chip.setPadding(dp(12), dp(6), dp(12), dp(6));

        int accent = Theme.getColor(Theme.key_featuredStickers_addButton, getResourceProvider());
        int surface = Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, getResourceProvider());
        GradientDrawable bg = new GradientDrawable();
        bg.setCornerRadius(dp(16));
        if (selected) {
            bg.setColor(accent);
            chip.setTextColor(Theme.getColor(Theme.key_featuredStickers_buttonText, getResourceProvider()));
        } else {
            bg.setColor(Color.argb(26, Color.red(surface), Color.green(surface), Color.blue(surface)));
            chip.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, getResourceProvider()));
        }
        chip.setBackground(bg);
        chip.setOnClickListener(v -> onClick.run());

        LinearLayout.LayoutParams lp = LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, 32, Gravity.CENTER_VERTICAL, 0, 0, 6, 0);
        filterContainer.addView(chip, lp);
    }

    private void loadFromNetwork(boolean manual) {
        if (activeRequest != null) {
            activeRequest.cancel();
            activeRequest = null;
        }
        loading = true;
        lastError = null;
        updateStatusText();
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }

        activeRequest = XenogramAiClient.fetchModels(provider, new XenogramAiClient.Callback<ArrayList<XenogramAiModel>>() {
            @Override
            public void onSuccess(ArrayList<XenogramAiModel> result) {
                loading = false;
                lastError = null;
                activeRequest = null;
                allModels.clear();
                allModels.addAll(result);
                rebuildFilteredList();
                if (manual && getParentActivity() != null) {
                    BulletinFactory.of(XenogramModelPickerActivity.this)
                            .createSimpleBulletin(R.raw.chats_infotip, "Загружено моделей: " + result.size())
                            .show();
                }
            }

            @Override
            public void onError(String error) {
                loading = false;
                lastError = error;
                activeRequest = null;
                rebuildFilteredList();
            }
        });
    }

    private void rebuildFilteredList() {
        filteredModels.clear();
        String lowerQuery = query == null ? "" : query.trim().toLowerCase(Locale.ROOT);
        for (XenogramAiModel m : allModels) {
            if (activeFilter == FILTER_FREE && !m.isFree) {
                continue;
            }
            if (activeFilter == FILTER_AUDIO && !m.supportsAudio) {
                continue;
            }
            if (activeFilter == FILTER_VISION && !m.supportsVision) {
                continue;
            }
            if (activeFilter == FILTER_THINKING && !m.supportsReasoning) {
                continue;
            }
            if (!m.matchesQuery(lowerQuery)) {
                continue;
            }
            filteredModels.add(m);
        }

        if (sortMode == SORT_CHEAP) {
            Collections.sort(filteredModels, (a, b) -> {
                int c = Double.compare(a.sortPriceValue(), b.sortPriceValue());
                if (c != 0) return c;
                return a.getDisplayName().compareToIgnoreCase(b.getDisplayName());
            });
        } else if (sortMode == SORT_CONTEXT) {
            Collections.sort(filteredModels, (a, b) -> {
                int c = Integer.compare(b.contextLength, a.contextLength);
                if (c != 0) return c;
                return a.getDisplayName().compareToIgnoreCase(b.getDisplayName());
            });
        } else if (TextUtils.isEmpty(lowerQuery)) {
            // Keep selected model pinned near top when browsing without search
            String currentId = isOpenRouter ? XenogramAiConfig.getOpenRouterModelId() : XenogramAiConfig.getGeminiModelId();
            int idx = -1;
            for (int i = 0; i < filteredModels.size(); i++) {
                if (currentId.equals(filteredModels.get(i).id)) {
                    idx = i;
                    break;
                }
            }
            if (idx > 0) {
                XenogramAiModel chosen = filteredModels.remove(idx);
                filteredModels.add(0, chosen);
            }
        }

        updateStatusText();
        if (listView != null && listView.adapter != null) {
            listView.adapter.update(true);
        }
    }

    private void updateStatusText() {
        if (statusTextView == null) {
            return;
        }
        if (loading) {
            statusTextView.setText(allModels.isEmpty() ? "Загрузка каталога моделей..." : "Обновление каталога... Показано: " + filteredModels.size());
        } else if (!TextUtils.isEmpty(lastError) && allModels.isEmpty()) {
            statusTextView.setText("Ошибка загрузки");
        } else if (!TextUtils.isEmpty(lastError)) {
            statusTextView.setText("Кэш: " + filteredModels.size() + " из " + allModels.size() + " · Не удалось обновить");
        } else {
            statusTextView.setText("Найдено: " + filteredModels.size() + " из " + allModels.size() + " · Долгое нажатие — описание");
        }
    }

    @Override
    protected void fillItems(ArrayList<UItem> items, UniversalAdapter adapter) {
        if (filterBarRoot != null) {
            items.add(UItem.asCustom(ID_FILTER_BAR, filterBarRoot));
        }

        String currentId = isOpenRouter ? XenogramAiConfig.getOpenRouterModelId() : XenogramAiConfig.getGeminiModelId();

        if (!filteredModels.isEmpty()) {
            for (int i = 0; i < filteredModels.size(); i++) {
                XenogramAiModel model = filteredModels.get(i);
                UItem row = UItem.ofFactory(ModelRowFactory.class);
                row.id = 1000 + i;
                row.object = model;
                row.checked = currentId.equals(model.id);
                items.add(row);
            }
            items.add(UItem.asShadow("Цена указана за 1M токенов (вход / выход)."));
        } else if (loading) {
            items.add(UItem.asShadow("Загружаем актуальный список моделей..."));
        } else if (!TextUtils.isEmpty(lastError)) {
            items.add(UItem.asButton(ID_EMPTY_STATE, R.drawable.msg_retry, "Повторить загрузку"));
            items.add(UItem.asShadow(lastError));
        } else {
            items.add(UItem.asShadow("По вашему фильтру модели не найдены. Попробуйте изменить запрос или нажать «Все»."));
        }
    }

    @Override
    protected void onClick(UItem item, View view, int position, float x, float y) {
        if (item.id == ID_EMPTY_STATE) {
            loadFromNetwork(true);
            return;
        }
        if (item.object instanceof XenogramAiModel) {
            XenogramAiModel model = (XenogramAiModel) item.object;
            selectModel(model);
        }
    }

    @Override
    protected boolean onLongClick(UItem item, View view, int position, float x, float y) {
        if (item.object instanceof XenogramAiModel) {
            showModelDetailsDialog((XenogramAiModel) item.object);
            return true;
        }
        return false;
    }

    private void selectModel(XenogramAiModel model) {
        if (isOpenRouter) {
            XenogramAiConfig.setOpenRouterModel(model);
            XenogramAiConfig.setProvider(XenogramAiConfig.PROVIDER_OPENROUTER);
        } else {
            XenogramAiConfig.setGeminiModel(model);
            XenogramAiConfig.setProvider(XenogramAiConfig.PROVIDER_GEMINI);
        }
        if (getParentActivity() != null) {
            BulletinFactory.of(this)
                    .createSimpleBulletin(R.raw.chats_infotip, "Выбрана модель: " + model.getDisplayName())
                    .show();
        }
        finishFragment();
    }

    private void showModelDetailsDialog(XenogramAiModel model) {
        Context context = getParentActivity();
        if (context == null) {
            return;
        }
        StringBuilder sb = new StringBuilder();
        sb.append("ID: ").append(model.id).append("\n");
        sb.append("Цена: ").append(model.formatPriceDetail()).append("\n");
        String ctx = model.formatContext();
        if (!TextUtils.isEmpty(ctx)) {
            sb.append("Контекст: ").append(ctx).append(" токенов\n");
        }
        ArrayList<String> caps = new ArrayList<>();
        if (model.supportsAudio) caps.add("Аудио");
        if (model.supportsVision) caps.add("Фото");
        if (model.supportsReasoning) caps.add("Thinking / Reasoning");
        sb.append("Возможности: ").append(caps.isEmpty() ? "Текст" : TextUtils.join(", ", caps));
        if (!TextUtils.isEmpty(model.description)) {
            sb.append("\n\n").append(model.description);
        }

        new AlertDialog.Builder(context, getResourceProvider())
                .setTitle(model.getDisplayName())
                .setMessage(sb.toString())
                .setPositiveButton("Выбрать", (d, w) -> selectModel(model))
                .setNegativeButton("Закрыть", null)
                .show();
    }

    public static class ModelRowView extends LinearLayout {
        private final TextView nameView;
        private final TextView priceBadge;
        private final ImageView checkView;
        private final TextView idView;
        private final TextView metaView;
        private final Paint dividerPaint = new Paint();
        private final Theme.ResourcesProvider resourcesProvider;
        private boolean needDivider;

        public ModelRowView(Context context, Theme.ResourcesProvider resourcesProvider) {
            super(context);
            this.resourcesProvider = resourcesProvider;
            setOrientation(VERTICAL);
            setPadding(dp(16), dp(10), dp(16), dp(10));
            setMinimumHeight(dp(64));
            setWillNotDraw(false);
            setBackground(Theme.getSelectorDrawable(false));

            dividerPaint.setColor(Theme.getColor(Theme.key_divider, resourcesProvider));
            dividerPaint.setStrokeWidth(Math.max(1, dp(0.5f)));

            LinearLayout topRow = new LinearLayout(context);
            topRow.setOrientation(HORIZONTAL);
            topRow.setGravity(Gravity.CENTER_VERTICAL);

            nameView = new TextView(context);
            nameView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
            nameView.setTypeface(AndroidUtilities.bold());
            nameView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteBlackText, resourcesProvider));
            nameView.setSingleLine(true);
            nameView.setEllipsize(TextUtils.TruncateAt.END);
            topRow.addView(nameView, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL, 0, 0, 8, 0));

            priceBadge = new TextView(context);
            priceBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11.5f);
            priceBadge.setTypeface(AndroidUtilities.bold());
            priceBadge.setSingleLine(true);
            priceBadge.setPadding(dp(8), dp(2), dp(8), dp(2));
            topRow.addView(priceBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));

            checkView = new ImageView(context);
            checkView.setImageResource(R.drawable.msg_check_s);
            checkView.setColorFilter(new PorterDuffColorFilter(
                    Theme.getColor(Theme.key_featuredStickers_addButton, resourcesProvider),
                    PorterDuff.Mode.SRC_IN
            ));
            checkView.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            topRow.addView(checkView, LayoutHelper.createLinear(18, 18, Gravity.CENTER_VERTICAL, 6, 0, 0, 0));

            addView(topRow, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

            idView = new TextView(context);
            idView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
            idView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText, resourcesProvider));
            idView.setSingleLine(true);
            idView.setEllipsize(TextUtils.TruncateAt.END);
            idView.setTypeface(Typeface.MONOSPACE);
            addView(idView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));

            metaView = new TextView(context);
            metaView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
            metaView.setTextColor(Theme.getColor(Theme.key_windowBackgroundWhiteGrayText3, resourcesProvider));
            metaView.setSingleLine(true);
            metaView.setEllipsize(TextUtils.TruncateAt.END);
            addView(metaView, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, 0, 2, 0, 0));
        }

        public void bind(XenogramAiModel model, boolean selected, boolean divider) {
            needDivider = divider;
            nameView.setText(model.getDisplayName());
            idView.setText(model.id);

            String meta = model.formatMetaLine();
            if (TextUtils.isEmpty(meta)) {
                metaView.setVisibility(GONE);
            } else {
                metaView.setVisibility(VISIBLE);
                metaView.setText(meta);
            }

            priceBadge.setText(model.formatPriceBadge());
            GradientDrawable badgeBg = new GradientDrawable();
            badgeBg.setCornerRadius(dp(10));
            if (model.isFree) {
                badgeBg.setColor(0x2234C759);
                priceBadge.setTextColor(0xFF28A745);
            } else {
                int blue = Theme.getColor(Theme.key_windowBackgroundWhiteBlueText4, resourcesProvider);
                badgeBg.setColor(Color.argb(26, Color.red(blue), Color.green(blue), Color.blue(blue)));
                priceBadge.setTextColor(blue);
            }
            priceBadge.setBackground(badgeBg);

            checkView.setVisibility(selected ? VISIBLE : GONE);
            invalidate();
        }

        @Override
        protected void onDraw(Canvas canvas) {
            super.onDraw(canvas);
            if (needDivider) {
                canvas.drawLine(dp(16), getHeight() - 1, getWidth(), getHeight() - 1, dividerPaint);
            }
        }
    }

    public static class ModelRowFactory extends UItem.UItemFactory<ModelRowView> {
        @Override
        public ModelRowView createView(Context context, RecyclerListView listView, int currentAccount, int classGuid, Theme.ResourcesProvider resourcesProvider) {
            return new ModelRowView(context, resourcesProvider);
        }

        @Override
        public void bindView(View view, UItem item, boolean divider, UniversalAdapter adapter, UniversalRecyclerView listView) {
            if (view instanceof ModelRowView && item.object instanceof XenogramAiModel) {
                ((ModelRowView) view).bind((XenogramAiModel) item.object, item.checked, divider);
            }
        }

        @Override
        public boolean isClickable() {
            return true;
        }
    }
}
