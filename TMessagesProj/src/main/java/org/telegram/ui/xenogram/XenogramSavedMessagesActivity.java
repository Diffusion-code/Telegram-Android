package org.telegram.ui.xenogram;

import static org.telegram.messenger.AndroidUtilities.dp;

import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Choreographer;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import org.telegram.messenger.AndroidUtilities;
import org.telegram.ui.ActionBar.AlertDialog;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.Components.LayoutHelper;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public class XenogramSavedMessagesActivity extends BaseFragment {

    private static final int COLOR_BG = 0xFF0E1014;
    private static final int COLOR_SURFACE_GLASS = 0xD9161920;
    private static final int COLOR_SURFACE_MATTE = 0xFF17191E;
    private static final int COLOR_BUBBLE_GLASS = 0xE622262F;
    private static final int COLOR_BUBBLE_MATTE = 0xFF23262E;
    private static final int COLOR_BORDER = 0x24FFFFFF;
    private static final int COLOR_BORDER_STRONG = 0x38FFFFFF;
    private static final int COLOR_TEXT = 0xFFF2F4F7;
    private static final int COLOR_TEXT_MUTED = 0xFF98A0AE;

    private LinearLayout rootLayout;
    private LinearLayout topBar;
    private LinearLayout pinnedBar;
    private TextView pinnedText;
    private TextView fpsBadge;
    private RecyclerView listView;
    private LinearLayoutManager layoutManager;
    private MessageAdapter adapter;
    private TextView emptyView;
    private LinearLayout editBanner;
    private TextView editBannerText;
    private LinearLayout composerBar;
    private FrameLayout inputWrap;
    private EditText inputField;
    private FrameLayout sendButton;
    private XenogramBadgeView.IconView sendIcon;

    private final List<XenogramConfig.LocalMessage> messages = new ArrayList<>();
    private long editingMessageId = -1L;

    private boolean fpsRunning = false;
    private long fpsWindowStartNs = 0L;
    private int fpsFrameCount = 0;

    private final Choreographer.FrameCallback fpsCallback = new Choreographer.FrameCallback() {
        @Override
        public void doFrame(long frameTimeNanos) {
            if (!fpsRunning) {
                return;
            }
            if (fpsWindowStartNs == 0L) {
                fpsWindowStartNs = frameTimeNanos;
                fpsFrameCount = 0;
            } else {
                fpsFrameCount++;
                long elapsed = frameTimeNanos - fpsWindowStartNs;
                if (elapsed >= 500_000_000L) {
                    int fps = Math.round((fpsFrameCount * 1_000_000_000f) / elapsed);
                    if (fpsBadge != null) {
                        fpsBadge.setText(fps + " FPS");
                    }
                    fpsWindowStartNs = frameTimeNanos;
                    fpsFrameCount = 0;
                }
            }
            Choreographer.getInstance().postFrameCallback(this);
        }
    };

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

        rootLayout = new LinearLayout(context);
        rootLayout.setOrientation(LinearLayout.VERTICAL);
        rootLayout.setBackgroundColor(COLOR_BG);

        // Top smoked bar
        topBar = new LinearLayout(context);
        topBar.setOrientation(LinearLayout.HORIZONTAL);
        topBar.setGravity(Gravity.CENTER_VERTICAL);
        topBar.setPadding(dp(8), dp(8), dp(10), dp(8));

        FrameLayout backBtn = new FrameLayout(context);
        backBtn.setBackground(rounded(0x00000000, 0, 0, 20));
        backBtn.addView(new XenogramBadgeView.IconView(context, XenogramBadgeView.IconView.ICON_BACK, COLOR_TEXT),
                LayoutHelper.createFrame(24, 24, Gravity.CENTER));
        backBtn.setOnClickListener(v -> {
            AndroidUtilities.hideKeyboard(inputField);
            finishFragment();
        });
        topBar.addView(backBtn, LayoutHelper.createLinear(40, 40, Gravity.CENTER_VERTICAL, 0, 0, 4, 0));

        XenogramBadgeView badge = new XenogramBadgeView(context);
        badge.setShowSubLabel(false);
        topBar.addView(badge, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL, 2, 0, 10, 0));

        LinearLayout titleCol = new LinearLayout(context);
        titleCol.setOrientation(LinearLayout.VERTICAL);
        TextView titleView = new TextView(context);
        titleView.setText("Избранное");
        titleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 17);
        titleView.setTypeface(AndroidUtilities.bold());
        titleView.setTextColor(COLOR_TEXT);
        titleView.setSingleLine(true);
        titleView.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(titleView);

        TextView subtitleView = new TextView(context);
        subtitleView.setText("Xenogram · локально, без аккаунта");
        subtitleView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12);
        subtitleView.setTextColor(COLOR_TEXT_MUTED);
        subtitleView.setSingleLine(true);
        subtitleView.setEllipsize(TextUtils.TruncateAt.END);
        titleCol.addView(subtitleView);
        topBar.addView(titleCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        fpsBadge = new TextView(context);
        fpsBadge.setText("-- FPS");
        fpsBadge.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        fpsBadge.setTypeface(Typeface.MONOSPACE);
        fpsBadge.setTextColor(0xFFD5DAE3);
        fpsBadge.setPadding(dp(8), dp(4), dp(8), dp(4));
        fpsBadge.setBackground(rounded(0x331F242E, COLOR_BORDER, 1f, 999));
        topBar.addView(fpsBadge, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL, 4, 0, 6, 0));

        FrameLayout settingsBtn = new FrameLayout(context);
        settingsBtn.setBackground(rounded(0x28FFFFFF, COLOR_BORDER, 1f, 12));
        settingsBtn.addView(new XenogramBadgeView.IconView(context, XenogramBadgeView.IconView.ICON_GEAR, COLOR_TEXT),
                LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        settingsBtn.setOnClickListener(v -> {
            AndroidUtilities.hideKeyboard(inputField);
            presentFragment(new XenogramSettingsActivity());
        });
        topBar.addView(settingsBtn, LayoutHelper.createLinear(38, 38, Gravity.CENTER_VERTICAL));

        rootLayout.addView(topBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View topDivider = new View(context);
        topDivider.setBackgroundColor(COLOR_BORDER);
        rootLayout.addView(topDivider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        // Pinned message bar
        pinnedBar = new LinearLayout(context);
        pinnedBar.setOrientation(LinearLayout.HORIZONTAL);
        pinnedBar.setGravity(Gravity.CENTER_VERTICAL);
        pinnedBar.setPadding(dp(14), dp(8), dp(14), dp(8));
        pinnedBar.setVisibility(View.GONE);

        View pinAccent = new View(context);
        pinAccent.setBackground(rounded(0xFFD6DBE4, 0, 0, 2));
        pinnedBar.addView(pinAccent, LayoutHelper.createLinear(3, 28, Gravity.CENTER_VERTICAL, 0, 0, 10, 0));

        LinearLayout pinCol = new LinearLayout(context);
        pinCol.setOrientation(LinearLayout.VERTICAL);
        TextView pinHeader = new TextView(context);
        pinHeader.setText("Закреплено");
        pinHeader.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 11);
        pinHeader.setTypeface(AndroidUtilities.bold());
        pinHeader.setTextColor(0xFFD5DAE3);
        pinCol.addView(pinHeader);

        pinnedText = new TextView(context);
        pinnedText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        pinnedText.setTextColor(COLOR_TEXT_MUTED);
        pinnedText.setSingleLine(true);
        pinnedText.setEllipsize(TextUtils.TruncateAt.END);
        pinCol.addView(pinnedText);
        pinnedBar.addView(pinCol, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));
        pinnedBar.setOnClickListener(v -> scrollToPinned());
        rootLayout.addView(pinnedBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Messages container
        FrameLayout contentFrame = new FrameLayout(context);
        listView = new RecyclerView(context);
        layoutManager = new LinearLayoutManager(context);
        layoutManager.setStackFromEnd(true);
        listView.setLayoutManager(layoutManager);
        listView.setClipToPadding(false);
        listView.setPadding(dp(12), dp(12), dp(12), dp(12));
        adapter = new MessageAdapter();
        listView.setAdapter(adapter);
        contentFrame.addView(listView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.MATCH_PARENT));

        emptyView = new TextView(context);
        emptyView.setText("Локальное Избранное пусто.\nНапиши заметку ниже, чтобы проверить пузыри и настройки Xenogram.");
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 14);
        emptyView.setTextColor(COLOR_TEXT_MUTED);
        emptyView.setPadding(dp(28), dp(20), dp(28), dp(20));
        emptyView.setVisibility(View.GONE);
        contentFrame.addView(emptyView, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER));

        rootLayout.addView(contentFrame, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 0, 1f));

        // Edit banner
        editBanner = new LinearLayout(context);
        editBanner.setOrientation(LinearLayout.HORIZONTAL);
        editBanner.setGravity(Gravity.CENTER_VERTICAL);
        editBanner.setPadding(dp(14), dp(8), dp(8), dp(8));
        editBanner.setVisibility(View.GONE);

        editBannerText = new TextView(context);
        editBannerText.setText("Редактирование сообщения");
        editBannerText.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 12.5f);
        editBannerText.setTextColor(COLOR_TEXT);
        editBannerText.setSingleLine(true);
        editBannerText.setEllipsize(TextUtils.TruncateAt.END);
        editBanner.addView(editBannerText, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.CENTER_VERTICAL));

        FrameLayout cancelEdit = new FrameLayout(context);
        cancelEdit.addView(new XenogramBadgeView.IconView(context, XenogramBadgeView.IconView.ICON_CLOSE, COLOR_TEXT_MUTED),
                LayoutHelper.createFrame(20, 20, Gravity.CENTER));
        cancelEdit.setOnClickListener(v -> cancelEditing());
        editBanner.addView(cancelEdit, LayoutHelper.createLinear(34, 34, Gravity.CENTER_VERTICAL));
        rootLayout.addView(editBanner, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        View bottomDivider = new View(context);
        bottomDivider.setBackgroundColor(COLOR_BORDER);
        rootLayout.addView(bottomDivider, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, 1));

        // Composer bar
        composerBar = new LinearLayout(context);
        composerBar.setOrientation(LinearLayout.HORIZONTAL);
        composerBar.setGravity(Gravity.BOTTOM);
        composerBar.setPadding(dp(10), dp(8), dp(10), dp(10));

        inputWrap = new FrameLayout(context);
        inputWrap.setPadding(dp(14), dp(8), dp(14), dp(8));
        inputField = new EditText(context);
        inputField.setBackground(null);
        inputField.setHint("Написать в Избранное...");
        inputField.setHintTextColor(0xFF717987);
        inputField.setTextColor(COLOR_TEXT);
        inputField.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15);
        inputField.setMaxLines(5);
        inputField.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        inputField.setImeOptions(EditorInfo.IME_FLAG_NO_EXTRACT_UI);
        inputField.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
                updateSendButtonState();
            }

            @Override
            public void afterTextChanged(Editable s) {
            }
        });
        inputWrap.addView(inputField, LayoutHelper.createFrame(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT, Gravity.CENTER_VERTICAL));
        composerBar.addView(inputWrap, LayoutHelper.createLinear(0, LayoutHelper.WRAP_CONTENT, 1f, Gravity.BOTTOM, 0, 0, 8, 0));

        sendButton = new FrameLayout(context);
        sendIcon = new XenogramBadgeView.IconView(context, XenogramBadgeView.IconView.ICON_SEND, 0xFF0E1014);
        sendButton.addView(sendIcon, LayoutHelper.createFrame(22, 22, Gravity.CENTER));
        sendButton.setOnClickListener(v -> submitMessage());
        composerBar.addView(sendButton, LayoutHelper.createLinear(42, 42, Gravity.BOTTOM));

        rootLayout.addView(composerBar, LayoutHelper.createLinear(LayoutHelper.MATCH_PARENT, LayoutHelper.WRAP_CONTENT));

        // Safe system bar + IME insets for POCO X3 Pro / Android 12-16
        ViewCompat.setOnApplyWindowInsetsListener(rootLayout, (v, insets) -> {
            Insets sys = insets.getInsets(WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.displayCutout());
            Insets ime = insets.getInsets(WindowInsetsCompat.Type.ime());
            int topPad = Math.max(sys.top, AndroidUtilities.statusBarHeight);
            int bottomPad = Math.max(sys.bottom, ime.bottom);
            topBar.setPadding(dp(8), dp(8) + topPad, dp(10), dp(8));
            composerBar.setPadding(dp(10), dp(8), dp(10), dp(10) + bottomPad);
            return insets;
        });

        applyVisualPreferences();
        reloadMessages(true);
        updateSendButtonState();

        fragmentView = rootLayout;
        return rootLayout;
    }

    private void applyVisualPreferences() {
        boolean glass = XenogramConfig.isGlassPanels();
        int barFill = glass ? COLOR_SURFACE_GLASS : COLOR_SURFACE_MATTE;
        topBar.setBackgroundColor(barFill);
        pinnedBar.setBackgroundColor(glass ? 0xCC14171D : 0xFF15181D);
        editBanner.setBackgroundColor(glass ? 0xCC181C24 : 0xFF191C22);
        composerBar.setBackgroundColor(barFill);
        inputWrap.setBackground(rounded(glass ? 0xCC1E222B : 0xFF20232A, COLOR_BORDER, 1f, 22));
        fpsBadge.setVisibility(XenogramConfig.isShowFps() ? View.VISIBLE : View.GONE);
        if (adapter != null) {
            adapter.notifyDataSetChanged();
        }
    }

    private void updateSendButtonState() {
        boolean hasText = inputField != null && !TextUtils.isEmpty(inputField.getText().toString().trim());
        sendButton.setBackground(rounded(hasText ? 0xFFECEFF4 : 0xFF282C35, hasText ? 0 : COLOR_BORDER, 1f, 21));
        sendIcon.setIconColor(hasText ? 0xFF0E1014 : 0xFF7B8392);
        sendButton.setEnabled(hasText);
    }

    private void submitMessage() {
        String text = inputField.getText().toString().trim();
        if (text.isEmpty()) {
            return;
        }
        if (editingMessageId > 0) {
            XenogramConfig.updateLocalMessage(editingMessageId, text);
            cancelEditing();
            reloadMessages(false);
        } else {
            XenogramConfig.addLocalMessage(text);
            inputField.setText("");
            reloadMessages(true);
        }
    }

    private void cancelEditing() {
        editingMessageId = -1L;
        editBanner.setVisibility(View.GONE);
        if (inputField != null) {
            inputField.setText("");
        }
    }

    private void reloadMessages(boolean scrollToBottom) {
        messages.clear();
        messages.addAll(XenogramConfig.loadLocalMessages());
        adapter.notifyDataSetChanged();
        emptyView.setVisibility(messages.isEmpty() ? View.VISIBLE : View.GONE);

        XenogramConfig.LocalMessage latestPinned = null;
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).pinned) {
                latestPinned = messages.get(i);
                break;
            }
        }
        if (latestPinned != null) {
            pinnedBar.setVisibility(View.VISIBLE);
            pinnedText.setText(latestPinned.text.replace('\n', ' '));
        } else {
            pinnedBar.setVisibility(View.GONE);
        }

        if (scrollToBottom && !messages.isEmpty()) {
            listView.post(() -> listView.scrollToPosition(messages.size() - 1));
        }
    }

    private void scrollToPinned() {
        for (int i = messages.size() - 1; i >= 0; i--) {
            if (messages.get(i).pinned) {
                listView.smoothScrollToPosition(i);
                return;
            }
        }
    }

    private void showMessageActions(XenogramConfig.LocalMessage msg) {
        if (getParentActivity() == null) {
            return;
        }
        String pinLabel = msg.pinned ? "Открепить" : "Закрепить";
        new AlertDialog.Builder(getParentActivity())
                .setTitle("Сообщение #" + msg.id)
                .setItems(new CharSequence[]{"Копировать", "Изменить", pinLabel, "Удалить"}, (dialog, which) -> {
                    if (which == 0) {
                        ClipboardManager cm = (ClipboardManager) getParentActivity().getSystemService(Context.CLIPBOARD_SERVICE);
                        if (cm != null) {
                            cm.setPrimaryClip(ClipData.newPlainText("Xenogram", msg.text));
                            Toast.makeText(getParentActivity(), "Скопировано", Toast.LENGTH_SHORT).show();
                        }
                    } else if (which == 1) {
                        editingMessageId = msg.id;
                        editBanner.setVisibility(View.VISIBLE);
                        editBannerText.setText("Редактирование: " + msg.text.replace('\n', ' '));
                        inputField.setText(msg.text);
                        inputField.setSelection(msg.text.length());
                        inputField.requestFocus();
                        AndroidUtilities.showKeyboard(inputField);
                    } else if (which == 2) {
                        XenogramConfig.togglePinLocalMessage(msg.id);
                        reloadMessages(false);
                    } else if (which == 3) {
                        if (editingMessageId == msg.id) {
                            cancelEditing();
                        }
                        XenogramConfig.deleteLocalMessage(msg.id);
                        reloadMessages(false);
                    }
                })
                .setNegativeButton("Отмена", null)
                .show();
    }

    private void startFpsLoop() {
        if (fpsRunning || !XenogramConfig.isShowFps()) {
            return;
        }
        fpsRunning = true;
        fpsWindowStartNs = 0L;
        fpsFrameCount = 0;
        Choreographer.getInstance().postFrameCallback(fpsCallback);
    }

    private void stopFpsLoop() {
        if (!fpsRunning) {
            return;
        }
        fpsRunning = false;
        Choreographer.getInstance().removeFrameCallback(fpsCallback);
    }

    @Override
    public void onResume() {
        super.onResume();
        if (rootLayout != null) {
            applyVisualPreferences();
            reloadMessages(false);
            if (XenogramConfig.isShowFps()) {
                startFpsLoop();
            } else {
                stopFpsLoop();
            }
        }
    }

    @Override
    public void onPause() {
        stopFpsLoop();
        super.onPause();
    }

    @Override
    public void onFragmentDestroy() {
        stopFpsLoop();
        super.onFragmentDestroy();
    }

    @Override
    public boolean isLightStatusBar() {
        return false;
    }

    @Override
    public int getNavigationBarColor() {
        return COLOR_SURFACE_MATTE;
    }

    private final class MessageAdapter extends RecyclerView.Adapter<MessageHolder> {

        private final SimpleDateFormat fmtSec = new SimpleDateFormat("HH:mm:ss", Locale.getDefault());
        private final SimpleDateFormat fmtMin = new SimpleDateFormat("HH:mm", Locale.getDefault());

        @NonNull
        @Override
        public MessageHolder onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
            FrameLayout row = new FrameLayout(parent.getContext());
            row.setLayoutParams(new RecyclerView.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
            LinearLayout bubble = new LinearLayout(parent.getContext());
            bubble.setOrientation(LinearLayout.VERTICAL);

            TextView body = new TextView(parent.getContext());
            body.setTextColor(COLOR_TEXT);
            body.setLineSpacing(dp(2), 1f);
            bubble.addView(body, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT));

            TextView meta = new TextView(parent.getContext());
            meta.setTextColor(COLOR_TEXT_MUTED);
            meta.setTypeface(Typeface.MONOSPACE);
            meta.setGravity(Gravity.END);
            bubble.addView(meta, LayoutHelper.createLinear(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END, 0, 4, 0, 0));

            row.addView(bubble, LayoutHelper.createFrame(LayoutHelper.WRAP_CONTENT, LayoutHelper.WRAP_CONTENT, Gravity.END, 44, 4, 0, 4));
            return new MessageHolder(row, bubble, body, meta);
        }

        @Override
        public void onBindViewHolder(@NonNull MessageHolder h, int position) {
            XenogramConfig.LocalMessage msg = messages.get(position);
            boolean compact = XenogramConfig.isCompactBubbles();
            boolean glass = XenogramConfig.isGlassPanels();
            int radiusDp = XenogramConfig.getBubbleRadiusDp();
            float scale = XenogramConfig.getFontScalePercent() / 100f;

            int padH = dp(compact ? 11 : 14);
            int padV = dp(compact ? 7 : 10);
            h.bubble.setPadding(padH, padV, padH, dp(compact ? 5 : 8));
            h.bubble.setBackground(rounded(glass ? COLOR_BUBBLE_GLASS : COLOR_BUBBLE_MATTE, glass ? COLOR_BORDER_STRONG : COLOR_BORDER, 1f, radiusDp));

            h.body.setText(msg.text);
            h.body.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 15f * scale);

            String time = (XenogramConfig.isShowSeconds() ? fmtSec : fmtMin).format(new Date(msg.timestampMs));
            StringBuilder metaText = new StringBuilder();
            if (msg.pinned) {
                metaText.append("pin  ");
            }
            if (msg.edited) {
                metaText.append("ред.  ");
            }
            metaText.append(time);
            h.meta.setText(metaText.toString());
            h.meta.setTextSize(TypedValue.COMPLEX_UNIT_DIP, 10.5f * Math.max(0.9f, Math.min(1.1f, scale)));

            View.OnClickListener clickListener = v -> showMessageActions(msg);
            h.bubble.setOnClickListener(clickListener);
            h.bubble.setOnLongClickListener(v -> {
                showMessageActions(msg);
                return true;
            });
        }

        @Override
        public int getItemCount() {
            return messages.size();
        }
    }

    private static final class MessageHolder extends RecyclerView.ViewHolder {
        final LinearLayout bubble;
        final TextView body;
        final TextView meta;

        MessageHolder(@NonNull View itemView, LinearLayout bubble, TextView body, TextView meta) {
            super(itemView);
            this.bubble = bubble;
            this.body = body;
            this.meta = meta;
        }
    }
}
