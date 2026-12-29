package com.dgxohq.snapharness;

import android.content.ContentUris;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.Telephony;
import android.telephony.SmsManager;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * SMS lewat provider dan SmsManager, tanpa membuka aplikasi Pesan.
 * Batas Android: menulis/menghapus SMS di provider hanya boleh untuk
 * aplikasi SMS default. delete_sms mencobanya dan melaporkan hasil
 * persisnya; kalau ditolak sistem, blocked=true beserta sebabnya,
 * bukan diklaim berhasil.
 */
public final class SmsAdapter {
    private final Context context;

    public SmsAdapter(Context context) {
        this.context = context;
    }

    private JSONObject row(Cursor cursor) throws Exception {
        return new JSONObject()
                .put("sms_id", cursor.getLong(0))
                .put("address", orEmpty(cursor.getString(1)))
                .put("body", orEmpty(cursor.getString(2)))
                .put("date_ms", cursor.getLong(3))
                .put("type", cursor.getInt(4))
                .put("read", cursor.getInt(5) != 0);
    }

    private static final String[] PROJECTION = {
            Telephony.Sms._ID, Telephony.Sms.ADDRESS, Telephony.Sms.BODY,
            Telephony.Sms.DATE, Telephony.Sms.TYPE, Telephony.Sms.READ};

    public JSONObject list(int limit, int offset) throws Exception {
        JSONArray messages = new JSONArray();
        int skipped = 0;
        int total = 0;
        try (Cursor cursor = context.getContentResolver().query(
                Telephony.Sms.CONTENT_URI, PROJECTION, null, null,
                Telephony.Sms.DATE + " DESC")) {
            while (cursor != null && cursor.moveToNext()) {
                total++;
                if (skipped < offset) {
                    skipped++;
                    continue;
                }
                if (messages.length() < limit) {
                    messages.put(row(cursor));
                }
            }
        }
        return new JSONObject().put("route", "api")
                .put("messages", messages).put("total", total)
                .put("offset", offset)
                .put("has_more", offset + messages.length() < total);
    }

    /** Baca satu SMS berdasarkan sms_id, atau cari teks/alamat. */
    public JSONObject read(JSONObject request) throws Exception {
        if (request.has("sms_id")) {
            Uri uri = ContentUris.withAppendedId(
                    Telephony.Sms.CONTENT_URI, request.getLong("sms_id"));
            try (Cursor cursor = context.getContentResolver().query(
                    uri, PROJECTION, null, null, null)) {
                if (cursor != null && cursor.moveToFirst()) {
                    return new JSONObject().put("route", "api")
                            .put("message", row(cursor));
                }
            }
            throw new IllegalArgumentException(
                    "SMS tidak ditemukan: " + request.getLong("sms_id"));
        }
        String text = request.getString("text");
        JSONArray messages = new JSONArray();
        int limit = Math.max(1, Math.min(request.optInt("limit", 20), 100));
        try (Cursor cursor = context.getContentResolver().query(
                Telephony.Sms.CONTENT_URI, PROJECTION,
                Telephony.Sms.BODY + " LIKE ? OR "
                        + Telephony.Sms.ADDRESS + " LIKE ?",
                new String[]{"%" + text + "%", "%" + text + "%"},
                Telephony.Sms.DATE + " DESC")) {
            while (cursor != null && cursor.moveToNext()
                    && messages.length() < limit) {
                messages.put(row(cursor));
            }
        }
        return new JSONObject().put("route", "api")
                .put("messages", messages);
    }

    public JSONObject send(String number, String text) throws Exception {
        SmsManager manager = context.getSystemService(SmsManager.class);
        if (manager == null) {
            throw new IllegalStateException("SmsManager tidak tersedia");
        }
        ArrayList<String> parts = manager.divideMessage(text);
        if (parts.size() <= 1) {
            manager.sendTextMessage(number, null, text, null, null);
        } else {
            manager.sendMultipartTextMessage(
                    number, null, parts, null, null);
        }
        return new JSONObject().put("route", "api")
                .put("number", number)
                .put("parts", parts.size());
    }

    public JSONObject delete(JSONObject request) throws Exception {
        long smsId = request.getLong("sms_id");
        Uri uri = ContentUris.withAppendedId(
                Telephony.Sms.CONTENT_URI, smsId);
        JSONObject out = new JSONObject().put("route", "api")
                .put("sms_id", smsId);
        try {
            int deleted = context.getContentResolver()
                    .delete(uri, null, null);
            return out.put("deleted", deleted)
                    .put("blocked", deleted == 0)
                    .put("note", deleted == 0
                            ? "tidak ada baris terhapus; Android hanya "
                            + "mengizinkan aplikasi SMS default menghapus "
                            + "SMS, atau sms_id sudah tidak ada"
                            : "terhapus");
        } catch (SecurityException denied) {
            return out.put("deleted", 0).put("blocked", true)
                    .put("note", "ditolak Android: menghapus SMS hanya "
                            + "boleh untuk aplikasi SMS default ("
                            + denied.getMessage() + ")");
        }
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
