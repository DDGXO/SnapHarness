package com.dgxohq.snapharness;

import android.app.AlarmManager;
import android.content.Context;
import android.content.Intent;
import android.provider.AlarmClock;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Alarm lewat intent lewati-UI aplikasi Jam, dicatat di AlarmStore
 * supaya bisa didaftar, dimatikan, dinyalakan lagi, dan diubah.
 * EXTRA_SKIP_UI membuat aplikasi Jam bekerja tanpa tampil, jadi
 * foreground pengguna (misalnya game) tidak direbut.
 */
public final class AlarmAdapter {
    private final Context context;
    private final AlarmStore store;

    public AlarmAdapter(Context context) {
        this.context = context;
        this.store = new AlarmStore(context);
    }

    private void sendSetIntent(int hour, int minute, String message,
                               JSONArray days) throws Exception {
        Intent intent = new Intent(AlarmClock.ACTION_SET_ALARM);
        intent.putExtra(AlarmClock.EXTRA_HOUR, hour);
        intent.putExtra(AlarmClock.EXTRA_MINUTES, minute);
        intent.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        if (message != null && !message.isEmpty()) {
            intent.putExtra(AlarmClock.EXTRA_MESSAGE, message);
        }
        if (days != null && days.length() > 0) {
            ArrayList<Integer> list = new ArrayList<>();
            for (int i = 0; i < days.length(); i++) {
                list.add(days.getInt(i));
            }
            intent.putExtra(AlarmClock.EXTRA_DAYS, list);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    private void sendDismissIntent(int hour, int minute, String message) {
        Intent intent = new Intent(AlarmClock.ACTION_DISMISS_ALARM);
        intent.putExtra(AlarmClock.EXTRA_HOUR, hour);
        intent.putExtra(AlarmClock.EXTRA_MINUTES, minute);
        intent.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        intent.putExtra(AlarmClock.EXTRA_ALARM_SEARCH_MODE,
                AlarmClock.ALARM_SEARCH_MODE_TIME);
        if (message != null && !message.isEmpty()) {
            intent.putExtra(AlarmClock.EXTRA_MESSAGE, message);
        }
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
    }

    public JSONObject setAlarm(JSONObject request) throws Exception {
        int hour = request.getInt("hour");
        int minute = request.optInt("minute", 0);
        String message = request.optString("message", "");
        JSONArray days = request.optJSONArray("days");
        sendSetIntent(hour, minute, message, days);
        JSONObject record = store.add(hour, minute, message, days);
        return new JSONObject()
                .put("route", "skip_ui_intent")
                .put("alarm", record);
    }

    /** Matikan alarm tertentu; catatan lokal ditandai mati, tidak dihapus. */
    public JSONObject dismissAlarm(JSONObject request) throws Exception {
        JSONObject record = store.find(request);
        int hour = record != null ? record.optInt("hour")
                : request.getInt("hour");
        int minute = record != null ? record.optInt("minute")
                : request.optInt("minute", 0);
        String message = record != null ? record.optString("message")
                : request.optString("message", "");
        sendDismissIntent(hour, minute, message);
        JSONObject out = new JSONObject()
                .put("route", "skip_ui_intent")
                .put("hour", hour).put("minute", minute)
                .put("recorded", record != null);
        if (record != null) {
            record.put("enabled", false);
            store.update(record);
            out.put("alarm", record);
        }
        return out;
    }

    /** Nyalakan lagi alarm tercatat yang sedang mati. */
    public JSONObject enableAlarm(JSONObject request) throws Exception {
        JSONObject record = store.find(request);
        if (record == null) {
            throw new IllegalArgumentException(
                    "alarm tidak tercatat di SnapHarness, "
                            + "pakai set_alarm untuk membuat baru");
        }
        sendSetIntent(record.optInt("hour"), record.optInt("minute"),
                record.optString("message"),
                record.optJSONArray("days"));
        record.put("enabled", true);
        store.update(record);
        return new JSONObject().put("route", "skip_ui_intent")
                .put("alarm", record);
    }

    /** Hapus alarm tercatat: dimatikan di aplikasi Jam, catatan dibuang. */
    public JSONObject deleteAlarm(JSONObject request) throws Exception {
        JSONObject record = store.find(request);
        if (record == null) {
            throw new IllegalArgumentException(
                    "alarm tidak tercatat di SnapHarness");
        }
        sendDismissIntent(record.optInt("hour"), record.optInt("minute"),
                record.optString("message"));
        store.remove(record.optString("id"));
        return new JSONObject().put("route", "skip_ui_intent")
                .put("deleted", record);
    }

    /** Ubah jam/label/hari: alarm lama dimatikan, yang baru dipasang. */
    public JSONObject updateAlarm(JSONObject request) throws Exception {
        JSONObject record = store.find(request);
        if (record == null) {
            throw new IllegalArgumentException(
                    "alarm tidak tercatat di SnapHarness");
        }
        sendDismissIntent(record.optInt("hour"), record.optInt("minute"),
                record.optString("message"));
        int hour = request.has("new_hour") ? request.getInt("new_hour")
                : record.optInt("hour");
        int minute = request.has("new_minute")
                ? request.getInt("new_minute") : record.optInt("minute");
        String message = request.has("new_message")
                ? request.optString("new_message", "")
                : record.optString("message");
        JSONArray days = request.has("days")
                ? request.optJSONArray("days")
                : record.optJSONArray("days");
        sendSetIntent(hour, minute, message, days);
        record.put("hour", hour).put("minute", minute)
                .put("message", message)
                .put("days", days == null ? new JSONArray() : days)
                .put("enabled", true);
        store.update(record);
        return new JSONObject().put("route", "skip_ui_intent")
                .put("alarm", record);
    }

    /** Snooze alarm yang sedang bunyi, durasi menit (default 10). */
    public JSONObject snoozeAlarm(JSONObject request) throws Exception {
        int minutes = request.optInt("minutes", 10);
        Intent intent = new Intent(AlarmClock.ACTION_SNOOZE_ALARM);
        intent.putExtra(AlarmClock.EXTRA_ALARM_SNOOZE_DURATION, minutes);
        intent.putExtra(AlarmClock.EXTRA_SKIP_UI, true);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return new JSONObject().put("route", "skip_ui_intent")
                .put("snooze_minutes", minutes);
    }

    /** Daftar alarm buatan SnapHarness dari catatan lokal. */
    public JSONObject listAlarms() throws Exception {
        return new JSONObject().put("route", "local_store")
                .put("alarms", store.all())
                .put("note", "hanya alarm buatan SnapHarness; alarm "
                        + "manual di aplikasi Jam tidak tercatat");
    }

    /** Alarm berikutnya yang tercatat sistem, untuk readback. */
    public JSONObject nextAlarm() throws Exception {
        AlarmManager manager = (AlarmManager) context.getSystemService(
                Context.ALARM_SERVICE);
        JSONObject out = new JSONObject().put("route", "api");
        AlarmManager.AlarmClockInfo info = manager == null
                ? null : manager.getNextAlarmClock();
        if (info == null) {
            return out.put("next_alarm_ms", JSONObject.NULL);
        }
        return out.put("next_alarm_ms", info.getTriggerTime());
    }
}
