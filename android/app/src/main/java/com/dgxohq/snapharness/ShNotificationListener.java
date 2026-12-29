package com.dgxohq.snapharness;

import android.app.Notification;
import android.app.PendingIntent;
import android.app.RemoteInput;
import android.content.Intent;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Listener notifikasi untuk perintah background: daftar, hapus dari
 * shade, tekan aksi, dan balas cepat RemoteInput. Hanya hidup bila
 * manusia mengaktifkan akses notifikasi SnapHarness di pengaturan
 * sistem; tidak membuka UI apa pun.
 */
public final class ShNotificationListener
        extends NotificationListenerService {
    private static final int MAX_KEPT = 50;
    private static final Deque<JSONObject> RECENT = new ArrayDeque<>();
    private static volatile ShNotificationListener instance;

    @Override
    public void onListenerConnected() {
        instance = this;
    }

    @Override
    public void onListenerDisconnected() {
        if (instance == this) {
            instance = null;
        }
    }

    @Override
    public void onNotificationPosted(StatusBarNotification sbn) {
        try {
            JSONObject item = describe(sbn);
            synchronized (RECENT) {
                RECENT.removeIf(old -> sbn.getKey()
                        .equals(old.optString("key")));
                RECENT.addFirst(item);
                while (RECENT.size() > MAX_KEPT) {
                    RECENT.removeLast();
                }
            }
        } catch (Exception ignored) {
            // Notifikasi rusak tidak boleh menjatuhkan listener.
        }
    }

    @Override
    public void onNotificationRemoved(StatusBarNotification sbn) {
        synchronized (RECENT) {
            RECENT.removeIf(old -> sbn.getKey()
                    .equals(old.optString("key")));
        }
    }

    private static JSONObject describe(StatusBarNotification sbn)
            throws Exception {
        Notification notification = sbn.getNotification();
        Bundle extras = notification.extras;
        JSONArray actions = new JSONArray();
        boolean canReply = false;
        if (notification.actions != null) {
            for (int i = 0; i < notification.actions.length; i++) {
                Notification.Action action = notification.actions[i];
                boolean reply = false;
                if (action.getRemoteInputs() != null) {
                    for (RemoteInput input : action.getRemoteInputs()) {
                        if (input.getAllowFreeFormInput()) {
                            reply = true;
                        }
                    }
                }
                canReply = canReply || reply;
                actions.put(new JSONObject()
                        .put("index", i)
                        .put("title", action.title == null ? ""
                                : action.title.toString())
                        .put("reply", reply));
            }
        }
        return new JSONObject()
                .put("key", sbn.getKey())
                .put("package", sbn.getPackageName())
                .put("posted_ms", sbn.getPostTime())
                .put("title", text(extras, Notification.EXTRA_TITLE))
                .put("text", text(extras, Notification.EXTRA_TEXT))
                .put("clearable", sbn.isClearable())
                .put("actions", actions)
                .put("can_reply", canReply);
    }

    private static String text(Bundle extras, String key) {
        CharSequence value = extras == null ? null
                : extras.getCharSequence(key);
        return value == null ? "" : value.toString();
    }

    public static JSONArray recent(int limit) {
        JSONArray out = new JSONArray();
        synchronized (RECENT) {
            for (JSONObject item : RECENT) {
                if (out.length() >= limit) {
                    break;
                }
                out.put(item);
            }
        }
        return out;
    }

    private StatusBarNotification findActive(String key) {
        StatusBarNotification[] active = getActiveNotifications();
        if (active != null) {
            for (StatusBarNotification sbn : active) {
                if (key.equals(sbn.getKey())) {
                    return sbn;
                }
            }
        }
        return null;
    }

    private static ShNotificationListener require() {
        ShNotificationListener listener = instance;
        if (listener == null) {
            throw new IllegalStateException(
                    "listener notifikasi SnapHarness belum terhubung; "
                            + "aktifkan akses notifikasi di pengaturan");
        }
        return listener;
    }

    public static JSONObject dismiss(String key) throws Exception {
        ShNotificationListener listener = require();
        StatusBarNotification sbn = listener.findActive(key);
        if (sbn == null) {
            throw new IllegalArgumentException(
                    "notifikasi tidak aktif lagi: " + key);
        }
        listener.cancelNotification(key);
        return new JSONObject().put("route", "api")
                .put("key", key).put("dismissed", true)
                .put("clearable", sbn.isClearable());
    }

    public static JSONObject pressAction(JSONObject request)
            throws Exception {
        ShNotificationListener listener = require();
        String key = request.getString("key");
        StatusBarNotification sbn = listener.findActive(key);
        if (sbn == null) {
            throw new IllegalArgumentException(
                    "notifikasi tidak aktif lagi: " + key);
        }
        Notification.Action[] actions = sbn.getNotification().actions;
        if (actions == null || actions.length == 0) {
            throw new IllegalArgumentException(
                    "notifikasi tidak punya aksi");
        }
        Notification.Action chosen = null;
        if (request.has("action_index")) {
            int index = request.getInt("action_index");
            if (index < 0 || index >= actions.length) {
                throw new IllegalArgumentException(
                        "action_index di luar jangkauan: " + index);
            }
            chosen = actions[index];
        } else {
            String title = request.optString("action_title", "");
            for (Notification.Action action : actions) {
                if (action.title != null
                        && title.equalsIgnoreCase(action.title.toString())) {
                    chosen = action;
                    break;
                }
            }
            if (chosen == null) {
                throw new IllegalArgumentException(
                        "aksi tidak ditemukan: " + title);
            }
        }
        chosen.actionIntent.send();
        return new JSONObject().put("route", "api")
                .put("key", key)
                .put("action", chosen.title == null ? ""
                        : chosen.title.toString());
    }

    /** Balas cepat lewat RemoteInput aksi balas notifikasi. */
    public static JSONObject reply(JSONObject request) throws Exception {
        ShNotificationListener listener = require();
        String key = request.getString("key");
        String text = request.getString("text");
        StatusBarNotification sbn = listener.findActive(key);
        if (sbn == null) {
            throw new IllegalArgumentException(
                    "notifikasi tidak aktif lagi: " + key);
        }
        Notification.Action[] actions = sbn.getNotification().actions;
        if (actions != null) {
            for (Notification.Action action : actions) {
                RemoteInput[] inputs = action.getRemoteInputs();
                if (inputs == null) {
                    continue;
                }
                for (RemoteInput input : inputs) {
                    if (!input.getAllowFreeFormInput()) {
                        continue;
                    }
                    Intent fill = new Intent();
                    Bundle results = new Bundle();
                    results.putCharSequence(input.getResultKey(), text);
                    RemoteInput.addResultsToIntent(
                            new RemoteInput[]{input}, fill, results);
                    action.actionIntent.send(listener, 0, fill);
                    return new JSONObject().put("route", "api")
                            .put("key", key).put("replied", true);
                }
            }
        }
        throw new IllegalArgumentException(
                "notifikasi tidak menyediakan balas cepat RemoteInput");
    }
}
