package com.dgxohq.snapharness;

import android.content.ContentUris;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CallLog;

import org.json.JSONArray;
import org.json.JSONObject;

/**
 * Telepon dan catatan telepon. Panggilan dimulai lewat ACTION_CALL
 * tanpa membuka dialer; layar panggilan sistem tetap muncul karena
 * itu permukaan panggilan Android sendiri, bukan aplikasi dialer.
 */
public final class PhoneAdapter {
    private final Context context;

    public PhoneAdapter(Context context) {
        this.context = context;
    }

    public JSONObject call(String number) throws Exception {
        Intent intent = new Intent(Intent.ACTION_CALL,
                Uri.parse("tel:" + Uri.encode(number)));
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        context.startActivity(intent);
        return new JSONObject().put("route", "api")
                .put("number", number);
    }

    public JSONObject callLog(int limit, int offset) throws Exception {
        String[] projection = {
                CallLog.Calls._ID, CallLog.Calls.NUMBER,
                CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE,
                CallLog.Calls.DURATION, CallLog.Calls.TYPE};
        JSONArray calls = new JSONArray();
        int skipped = 0;
        int total = 0;
        try (Cursor cursor = context.getContentResolver().query(
                CallLog.Calls.CONTENT_URI, projection, null, null,
                CallLog.Calls.DATE + " DESC")) {
            while (cursor != null && cursor.moveToNext()) {
                total++;
                if (skipped < offset) {
                    skipped++;
                    continue;
                }
                if (calls.length() >= limit) {
                    continue;
                }
                calls.put(new JSONObject()
                        .put("call_id", cursor.getLong(0))
                        .put("number", orEmpty(cursor.getString(1)))
                        .put("name", orEmpty(cursor.getString(2)))
                        .put("date_ms", cursor.getLong(3))
                        .put("duration_s", cursor.getLong(4))
                        .put("type", cursor.getInt(5)));
            }
        }
        return new JSONObject().put("route", "api")
                .put("calls", calls).put("total", total)
                .put("offset", offset)
                .put("has_more", offset + calls.length() < total);
    }

    /** Hapus satu catatan berdasarkan call_id, atau semua bila all=true. */
    public JSONObject deleteCallLog(JSONObject request) throws Exception {
        int deleted;
        JSONObject out = new JSONObject().put("route", "api");
        if (request.optBoolean("all", false)) {
            deleted = context.getContentResolver().delete(
                    CallLog.Calls.CONTENT_URI, null, null);
            out.put("all", true);
        } else {
            long callId = request.getLong("call_id");
            Uri uri = ContentUris.withAppendedId(
                    CallLog.Calls.CONTENT_URI, callId);
            deleted = context.getContentResolver()
                    .delete(uri, null, null);
            out.put("call_id", callId);
            if (deleted == 0) {
                throw new IllegalArgumentException(
                        "catatan panggilan tidak ditemukan: " + callId);
            }
        }
        return out.put("deleted", deleted);
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
