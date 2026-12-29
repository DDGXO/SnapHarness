package com.dgxohq.snapharness;

import android.content.Context;
import android.content.SharedPreferences;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.UUID;

/**
 * Catatan lokal alarm buatan SnapHarness. API publik aplikasi Jam
 * tidak menyediakan daftar alarm, jadi daftar/nyala/mati/ubah hanya
 * berlaku untuk alarm yang tercatat di sini. Alarm buatan manual di
 * aplikasi Jam tidak tercatat dan tidak bisa didaftar dari sini,
 * walau dismiss_alarm berdasarkan jam tetap dikirim ke aplikasi Jam.
 */
public final class AlarmStore {
    private static final String PREFS = "snapharness_alarms";
    private static final String KEY = "alarms";
    private final SharedPreferences prefs;

    public AlarmStore(Context context) {
        this.prefs = context.getSharedPreferences(
                PREFS, Context.MODE_PRIVATE);
    }

    public synchronized JSONArray all() {
        try {
            return new JSONArray(prefs.getString(KEY, "[]"));
        } catch (Exception broken) {
            return new JSONArray();
        }
    }

    private synchronized void save(JSONArray alarms) {
        prefs.edit().putString(KEY, alarms.toString()).apply();
    }

    public synchronized JSONObject add(int hour, int minute, String message,
                                       JSONArray days) throws Exception {
        JSONObject record = new JSONObject()
                .put("id", UUID.randomUUID().toString().substring(0, 8))
                .put("hour", hour)
                .put("minute", minute)
                .put("message", message == null ? "" : message)
                .put("days", days == null ? new JSONArray() : days)
                .put("enabled", true)
                .put("created_ms", System.currentTimeMillis());
        JSONArray alarms = all();
        alarms.put(record);
        save(alarms);
        return record;
    }

    /** Cari berdasarkan id, atau jam+menit (+label bila diberikan). */
    public synchronized JSONObject find(JSONObject request) {
        String id = request.optString("id", "");
        JSONArray alarms = all();
        for (int i = 0; i < alarms.length(); i++) {
            JSONObject record = alarms.optJSONObject(i);
            if (record == null) {
                continue;
            }
            if (!id.isEmpty()) {
                if (id.equals(record.optString("id"))) {
                    return record;
                }
                continue;
            }
            if (request.has("hour")
                    && record.optInt("hour") == request.optInt("hour")
                    && record.optInt("minute")
                            == request.optInt("minute", 0)) {
                String message = request.optString("message", "");
                if (message.isEmpty()
                        || message.equals(record.optString("message"))) {
                    return record;
                }
            }
        }
        return null;
    }

    public synchronized void update(JSONObject record) throws Exception {
        JSONArray alarms = all();
        for (int i = 0; i < alarms.length(); i++) {
            JSONObject item = alarms.optJSONObject(i);
            if (item != null && record.optString("id")
                    .equals(item.optString("id"))) {
                alarms.put(i, record);
                save(alarms);
                return;
            }
        }
        alarms.put(record);
        save(alarms);
    }

    public synchronized boolean remove(String id) {
        JSONArray alarms = all();
        JSONArray kept = new JSONArray();
        boolean removed = false;
        for (int i = 0; i < alarms.length(); i++) {
            JSONObject item = alarms.optJSONObject(i);
            if (item != null && id.equals(item.optString("id"))) {
                removed = true;
            } else if (item != null) {
                kept.put(item);
            }
        }
        if (removed) {
            save(kept);
        }
        return removed;
    }
}
