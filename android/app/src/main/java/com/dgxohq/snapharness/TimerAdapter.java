package com.dgxohq.snapharness;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.UUID;

/**
 * Mesin timer SnapHarness sendiri. Intent aplikasi Jam tidak
 * menyediakan jeda/lanjut/batal/sisa waktu, jadi timer dicatat lokal
 * dan dibangunkan AlarmManager; TimerReceiver membunyikan notifikasi
 * saat waktunya habis, tanpa membuka aplikasi apa pun di layar.
 */
public final class TimerAdapter {
    private static final String PREFS = "snapharness_timers";
    private static final String KEY = "timers";
    private final Context context;
    private final SharedPreferences prefs;

    public TimerAdapter(Context context) {
        this.context = context;
        this.prefs = context.getSharedPreferences(
                PREFS, Context.MODE_PRIVATE);
    }

    private synchronized JSONArray all() {
        try {
            return new JSONArray(prefs.getString(KEY, "[]"));
        } catch (Exception broken) {
            return new JSONArray();
        }
    }

    private synchronized void save(JSONArray timers) {
        prefs.edit().putString(KEY, timers.toString()).apply();
    }

    private JSONObject find(JSONArray timers, JSONObject request) {
        String id = request.optString("id", "");
        JSONObject latest = null;
        for (int i = 0; i < timers.length(); i++) {
            JSONObject timer = timers.optJSONObject(i);
            if (timer == null) {
                continue;
            }
            if (!id.isEmpty() && id.equals(timer.optString("id"))) {
                return timer;
            }
            if (latest == null || timer.optLong("created_ms")
                    > latest.optLong("created_ms")) {
                latest = timer;
            }
        }
        return id.isEmpty() ? latest : null;
    }

    private PendingIntent pendingIntent(JSONObject timer) {
        Intent intent = new Intent(context, TimerReceiver.class);
        intent.setAction("com.dgxohq.snapharness.TIMER_DONE");
        intent.putExtra("id", timer.optString("id"));
        intent.putExtra("message", timer.optString("message"));
        return PendingIntent.getBroadcast(context,
                timer.optString("id").hashCode(), intent,
                PendingIntent.FLAG_UPDATE_CURRENT
                        | PendingIntent.FLAG_IMMUTABLE);
    }

    /** Jadwalkan bangun; tepat waktu bila izin exact alarm diberikan. */
    private boolean schedule(JSONObject timer) {
        AlarmManager manager = (AlarmManager) context.getSystemService(
                Context.ALARM_SERVICE);
        if (manager == null) {
            return false;
        }
        long endMs = timer.optLong("end_ms");
        boolean exact = Build.VERSION.SDK_INT < 31
                || manager.canScheduleExactAlarms();
        if (exact) {
            manager.setExactAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, endMs, pendingIntent(timer));
        } else {
            manager.setAndAllowWhileIdle(
                    AlarmManager.RTC_WAKEUP, endMs, pendingIntent(timer));
        }
        return exact;
    }

    private void unschedule(JSONObject timer) {
        AlarmManager manager = (AlarmManager) context.getSystemService(
                Context.ALARM_SERVICE);
        if (manager != null) {
            manager.cancel(pendingIntent(timer));
        }
    }

    private JSONObject view(JSONObject timer) throws Exception {
        JSONObject out = new JSONObject(timer.toString());
        long remaining = "running".equals(timer.optString("state"))
                ? Math.max(0, timer.optLong("end_ms")
                        - System.currentTimeMillis())
                : timer.optLong("remaining_ms");
        return out.put("remaining_ms", remaining);
    }

    public synchronized JSONObject setTimer(JSONObject request)
            throws Exception {
        int seconds = request.getInt("seconds");
        long now = System.currentTimeMillis();
        JSONObject timer = new JSONObject()
                .put("id", UUID.randomUUID().toString().substring(0, 8))
                .put("message", request.optString("message", ""))
                .put("seconds", seconds)
                .put("state", "running")
                .put("created_ms", now)
                .put("end_ms", now + seconds * 1000L)
                .put("remaining_ms", seconds * 1000L);
        boolean exact = schedule(timer);
        JSONArray timers = all();
        timers.put(timer);
        save(timers);
        return new JSONObject().put("route", "local_engine")
                .put("exact", exact).put("timer", view(timer));
    }

    public synchronized JSONObject cancelTimer(JSONObject request)
            throws Exception {
        JSONArray timers = all();
        JSONObject timer = find(timers, request);
        if (timer == null) {
            throw new IllegalArgumentException("timer tidak ditemukan");
        }
        unschedule(timer);
        JSONArray kept = new JSONArray();
        for (int i = 0; i < timers.length(); i++) {
            JSONObject item = timers.optJSONObject(i);
            if (item != null && !timer.optString("id")
                    .equals(item.optString("id"))) {
                kept.put(item);
            }
        }
        save(kept);
        return new JSONObject().put("route", "local_engine")
                .put("cancelled", view(timer));
    }

    public synchronized JSONObject pauseTimer(JSONObject request)
            throws Exception {
        JSONArray timers = all();
        JSONObject timer = find(timers, request);
        if (timer == null) {
            throw new IllegalArgumentException("timer tidak ditemukan");
        }
        if ("running".equals(timer.optString("state"))) {
            unschedule(timer);
            timer.put("remaining_ms", Math.max(0,
                    timer.optLong("end_ms") - System.currentTimeMillis()));
            timer.put("state", "paused");
            save(timers);
        }
        return new JSONObject().put("route", "local_engine")
                .put("timer", view(timer));
    }

    public synchronized JSONObject resumeTimer(JSONObject request)
            throws Exception {
        JSONArray timers = all();
        JSONObject timer = find(timers, request);
        if (timer == null) {
            throw new IllegalArgumentException("timer tidak ditemukan");
        }
        boolean exact = true;
        if ("paused".equals(timer.optString("state"))) {
            timer.put("end_ms", System.currentTimeMillis()
                    + timer.optLong("remaining_ms"));
            timer.put("state", "running");
            exact = schedule(timer);
            save(timers);
        }
        return new JSONObject().put("route", "local_engine")
                .put("exact", exact).put("timer", view(timer));
    }

    public synchronized JSONObject timerStatus(JSONObject request)
            throws Exception {
        JSONObject timer = find(all(), request);
        if (timer == null) {
            throw new IllegalArgumentException("timer tidak ditemukan");
        }
        return new JSONObject().put("route", "local_engine")
                .put("timer", view(timer));
    }

    public synchronized JSONObject listTimers() throws Exception {
        JSONArray timers = all();
        JSONArray out = new JSONArray();
        for (int i = 0; i < timers.length(); i++) {
            JSONObject timer = timers.optJSONObject(i);
            if (timer != null) {
                out.put(view(timer));
            }
        }
        return new JSONObject().put("route", "local_engine")
                .put("timers", out);
    }

    /** Dipanggil TimerReceiver saat timer habis: tandai selesai. */
    public synchronized void markDone(String id) {
        JSONArray timers = all();
        for (int i = 0; i < timers.length(); i++) {
            JSONObject timer = timers.optJSONObject(i);
            if (timer != null && id.equals(timer.optString("id"))) {
                try {
                    timer.put("state", "done");
                    timer.put("remaining_ms", 0);
                } catch (Exception ignored) {
                }
            }
        }
        save(timers);
    }
}
