package org.telegram.ui.xenogram;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Bundle;

import org.telegram.messenger.AccountInstance;
import org.telegram.messenger.AndroidUtilities;
import org.telegram.messenger.ApplicationLoader;
import org.telegram.messenger.MessageObject;
import org.telegram.messenger.MessagesController;
import org.telegram.messenger.MessagesStorage;
import org.telegram.messenger.NotificationCenter;
import org.telegram.messenger.UserConfig;
import org.telegram.messenger.Utilities;
import org.telegram.tgnet.RequestDelegate;
import org.telegram.tgnet.RequestDelegateTimestamp;
import org.telegram.tgnet.TLObject;
import org.telegram.tgnet.TLRPC;
import org.telegram.tgnet.tl.TL_update;
import org.telegram.ui.ActionBar.BaseFragment;
import org.telegram.ui.MainTabsActivity;

import java.util.ArrayList;

public final class XenogramOffline {

    public static final long OFFLINE_USER_ID = 5400000001L;
    private static final String PREFS_NAME = "xenogram_offline";
    private static final String KEY_ENABLED_PREFIX = "enabled_";
    private static final String KEY_NEXT_MSG_ID_PREFIX = "next_msg_id_";

    private XenogramOffline() {
    }

    private static SharedPreferences prefs() {
        return ApplicationLoader.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
    }

    public static boolean isOfflineAccount(int account) {
        try {
            return prefs().getBoolean(KEY_ENABLED_PREFIX + account, false);
        } catch (Exception ignore) {
            return false;
        }
    }

    public static void setOfflineAccount(int account, boolean enabled) {
        prefs().edit().putBoolean(KEY_ENABLED_PREFIX + account, enabled).apply();
    }

    public static synchronized int nextMessageId(int account) {
        SharedPreferences p = prefs();
        String key = KEY_NEXT_MSG_ID_PREFIX + account;
        int id = p.getInt(key, 2);
        p.edit().putInt(key, id + 1).apply();
        return id;
    }

    public static void enterOfflineMode(BaseFragment fragment, int currentAccount) {
        TLRPC.TL_user user = new TLRPC.TL_user();
        user.id = OFFLINE_USER_ID;
        user.access_hash = OFFLINE_USER_ID;
        user.first_name = "Xenogram";
        user.last_name = "Local";
        user.username = "xenogram_local";
        user.phone = "00000000054";
        user.self = true;
        user.flags = 1 | 2 | 4 | 8 | 16 | 1024;

        setOfflineAccount(currentAccount, true);
        prefs().edit().putInt(KEY_NEXT_MSG_ID_PREFIX + currentAccount, 2).apply();

        MessagesController.getInstance(currentAccount).cleanup();
        UserConfig.getInstance(currentAccount).clearConfig();
        MessagesController.getInstance(currentAccount).cleanup();
        UserConfig.getInstance(currentAccount).setCurrentUser(user);
        UserConfig.getInstance(currentAccount).setDialogsLoadOffset(0, Integer.MAX_VALUE, 0, 0, 0, 0, 0);
        UserConfig.getInstance(currentAccount).saveConfig(true);
        MessagesStorage.getInstance(currentAccount).cleanup(true);

        ArrayList<TLRPC.User> users = new ArrayList<>();
        users.add(user);
        MessagesStorage.getInstance(currentAccount).putUsersAndChats(users, null, true, true);
        MessagesController.getInstance(currentAccount).putUser(user, false);
        MessagesController.getInstance(currentAccount).putDialogsEndReachedAfterRegistration();

        int nowSec = (int) (System.currentTimeMillis() / 1000L);
        TLRPC.TL_peerUser peer = new TLRPC.TL_peerUser();
        peer.user_id = user.id;

        TLRPC.TL_message msg = new TLRPC.TL_message();
        msg.id = 1;
        msg.dialog_id = user.id;
        msg.peer_id = peer;
        msg.from_id = peer;
        msg.flags = 256;
        msg.out = true;
        msg.date = nowSec;
        msg.message = "Xenogram (Xe 54) · Локальный режим активен. Это оригинальный Telegram без входа в аккаунт.";
        msg.media = new TLRPC.TL_messageMediaEmpty();
        msg.send_state = MessageObject.MESSAGE_SEND_STATE_SENT;

        TLRPC.TL_dialog dialog = new TLRPC.TL_dialog();
        dialog.id = user.id;
        dialog.peer = peer;
        dialog.top_message = 1;
        dialog.read_inbox_max_id = 1;
        dialog.read_outbox_max_id = 1;
        dialog.notify_settings = new TLRPC.TL_peerNotifySettings();
        dialog.last_message_date = nowSec;
        dialog.pinned = true;
        dialog.pinnedNum = 0;

        TLRPC.TL_messages_dialogs dialogsRes = new TLRPC.TL_messages_dialogs();
        dialogsRes.dialogs.add(dialog);
        dialogsRes.messages.add(msg);
        dialogsRes.users.add(user);
        MessagesStorage.getInstance(currentAccount).putDialogs(dialogsRes, 0);

        if (fragment.getParentActivity() != null) {
            AndroidUtilities.setLightStatusBar(fragment.getParentActivity(), false);
        }
        Bundle args = new Bundle();
        args.putBoolean("afterSignup", true);
        MainTabsActivity mainTabsActivity = new MainTabsActivity();
        mainTabsActivity.prepareDialogsActivity(args);
        fragment.presentFragment(mainTabsActivity, true);
        NotificationCenter.getInstance(currentAccount).postNotificationName(NotificationCenter.mainUserInfoChanged);
    }

    public static void handleRequest(int currentAccount, TLObject object, RequestDelegate onComplete, RequestDelegateTimestamp onCompleteTimestamp) {
        Utilities.stageQueue.postRunnable(() -> {
            int nowSec = (int) (System.currentTimeMillis() / 1000L);
            if (object instanceof TLRPC.TL_messages_sendMessage) {
                TLRPC.TL_messages_sendMessage req = (TLRPC.TL_messages_sendMessage) object;
                int msgId = nextMessageId(currentAccount);
                TLRPC.TL_updateShortSentMessage res = new TLRPC.TL_updateShortSentMessage();
                res.id = msgId;
                res.out = true;
                res.flags = 2;
                res.pts = msgId;
                res.pts_count = 1;
                res.date = nowSec;
                if (req.entities != null && !req.entities.isEmpty()) {
                    res.entities = new ArrayList<>(req.entities);
                    res.flags |= 128;
                }
                deliver(currentAccount, res, null, onComplete, onCompleteTimestamp);
                return;
            }
            if (object instanceof TLRPC.TL_messages_editMessage) {
                TLRPC.TL_messages_editMessage req = (TLRPC.TL_messages_editMessage) object;
                long userId = UserConfig.getInstance(currentAccount).getClientUserId();
                if (userId == 0) {
                    userId = OFFLINE_USER_ID;
                }
                TLRPC.TL_peerUser selfPeer = new TLRPC.TL_peerUser();
                selfPeer.user_id = userId;

                TLRPC.TL_message edited = new TLRPC.TL_message();
                edited.id = req.id;
                edited.dialog_id = userId;
                edited.out = true;
                edited.date = nowSec;
                edited.edit_date = nowSec;
                edited.flags = TLRPC.MESSAGE_FLAG_EDITED | 256;
                edited.peer_id = selfPeer;
                edited.from_id = selfPeer;
                edited.message = req.message != null ? req.message : "";
                edited.media = new TLRPC.TL_messageMediaEmpty();
                if (req.entities != null && !req.entities.isEmpty()) {
                    edited.entities = new ArrayList<>(req.entities);
                    edited.flags |= TLRPC.MESSAGE_FLAG_HAS_ENTITIES;
                }

                TL_update.TL_updateEditMessage upd = new TL_update.TL_updateEditMessage();
                upd.message = edited;
                upd.pts = nextMessageId(currentAccount);
                upd.pts_count = 1;

                TLRPC.TL_updates updates = new TLRPC.TL_updates();
                updates.updates.add(upd);
                updates.date = nowSec;
                deliver(currentAccount, updates, null, onComplete, onCompleteTimestamp);
                return;
            }
            if (object instanceof TLRPC.TL_messages_deleteMessages) {
                TLRPC.TL_messages_affectedMessages res = new TLRPC.TL_messages_affectedMessages();
                res.pts = nextMessageId(currentAccount);
                res.pts_count = 1;
                deliver(currentAccount, res, null, onComplete, onCompleteTimestamp);
                return;
            }
            if (object instanceof TLRPC.TL_messages_updatePinnedMessage) {
                TLRPC.TL_messages_updatePinnedMessage req = (TLRPC.TL_messages_updatePinnedMessage) object;
                long userId = UserConfig.getInstance(currentAccount).getClientUserId();
                if (userId == 0) {
                    userId = OFFLINE_USER_ID;
                }
                TLRPC.TL_peerUser selfPeer = new TLRPC.TL_peerUser();
                selfPeer.user_id = userId;

                TL_update.TL_updatePinnedMessages upd = new TL_update.TL_updatePinnedMessages();
                upd.pinned = !req.unpin;
                upd.peer = selfPeer;
                upd.messages.add(req.id);
                upd.pts = nextMessageId(currentAccount);
                upd.pts_count = 1;

                TLRPC.TL_updates updates = new TLRPC.TL_updates();
                updates.updates.add(upd);
                updates.date = nowSec;
                deliver(currentAccount, updates, null, onComplete, onCompleteTimestamp);
                return;
            }
            if (object instanceof TLRPC.TL_messages_getDialogs) {
                deliver(currentAccount, new TLRPC.TL_messages_dialogs(), null, onComplete, onCompleteTimestamp);
                return;
            }
            if (object instanceof TLRPC.TL_messages_getHistory) {
                deliver(currentAccount, new TLRPC.TL_messages_messages(), null, onComplete, onCompleteTimestamp);
                return;
            }
            if (object instanceof TLRPC.TL_messages_getPinnedDialogs) {
                TLRPC.TL_messages_peerDialogs res = new TLRPC.TL_messages_peerDialogs();
                res.state = new TLRPC.TL_updates_state();
                deliver(currentAccount, res, null, onComplete, onCompleteTimestamp);
                return;
            }

            TLRPC.TL_error err = new TLRPC.TL_error();
            err.code = 406;
            err.text = "XENOGRAM_OFFLINE";
            deliver(currentAccount, null, err, onComplete, onCompleteTimestamp);
        });
    }

    private static void deliver(int currentAccount, TLObject response, TLRPC.TL_error error, RequestDelegate onComplete, RequestDelegateTimestamp onCompleteTimestamp) {
        if (onComplete != null) {
            onComplete.run(response, error);
        } else if (onCompleteTimestamp != null) {
            onCompleteTimestamp.run(response, error, System.currentTimeMillis() / 1000L);
        } else if (response instanceof TLRPC.Updates) {
            AccountInstance.getInstance(currentAccount).getMessagesController().processUpdates((TLRPC.Updates) response, false);
        }
    }
}
