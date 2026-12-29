package com.dgxohq.snapharness;

import org.json.JSONObject;

/**
 * Notifikasi background lewat listener: daftar, hapus dari shade,
 * tekan aksi, balas cepat. Tanpa membuka shade.
 */
public final class NotificationAdapter {
    public JSONObject list(int limit) throws Exception {
        return new JSONObject()
                .put("route", "api")
                .put("notifications",
                        ShNotificationListener.recent(limit));
    }

    public JSONObject dismiss(JSONObject request) throws Exception {
        return ShNotificationListener.dismiss(request.getString("key"));
    }

    public JSONObject action(JSONObject request) throws Exception {
        return ShNotificationListener.pressAction(request);
    }

    public JSONObject reply(JSONObject request) throws Exception {
        return ShNotificationListener.reply(request);
    }
}
