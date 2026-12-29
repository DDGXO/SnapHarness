package com.dgxohq.snapharness;

import android.content.ContentProviderOperation;
import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;

/**
 * Kontak lewat ContentProvider, tanpa membuka aplikasi Kontak.
 * Daftar dan cari memakai paging offset/limit dengan total, tidak
 * lagi mentok diam-diam di hasil pertama.
 */
public final class ContactsAdapter {
    private final Context context;

    public ContactsAdapter(Context context) {
        this.context = context;
    }

    public JSONObject list(int limit, int offset) throws Exception {
        return queryPhones(null, limit, offset);
    }

    public JSONObject search(String text, int limit, int offset)
            throws Exception {
        return queryPhones(text, limit, offset);
    }

    private JSONObject queryPhones(String text, int limit, int offset)
            throws Exception {
        String[] projection = {
                ContactsContract.CommonDataKinds.Phone.CONTACT_ID,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,
                ContactsContract.CommonDataKinds.Phone.NUMBER};
        String selection = text == null ? null
                : ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                        + " LIKE ?";
        String[] args = text == null ? null
                : new String[]{"%" + text + "%"};
        JSONArray contacts = new JSONArray();
        int skipped = 0;
        int total = 0;
        try (Cursor cursor = context.getContentResolver().query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection, selection, args,
                ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME
                        + " ASC")) {
            while (cursor != null && cursor.moveToNext()) {
                total++;
                if (skipped < offset) {
                    skipped++;
                    continue;
                }
                if (contacts.length() >= limit) {
                    continue;
                }
                contacts.put(new JSONObject()
                        .put("contact_id", cursor.getLong(0))
                        .put("name", orEmpty(cursor.getString(1)))
                        .put("number", orEmpty(cursor.getString(2))));
            }
        }
        return new JSONObject().put("route", "api")
                .put("contacts", contacts).put("total", total)
                .put("offset", offset)
                .put("has_more", offset + contacts.length() < total);
    }

    public JSONObject create(JSONObject request) throws Exception {
        String name = request.getString("name");
        String number = request.optString("number", "");
        ArrayList<ContentProviderOperation> ops = new ArrayList<>();
        ops.add(ContentProviderOperation
                .newInsert(ContactsContract.RawContacts.CONTENT_URI)
                .withValue(ContactsContract.RawContacts.ACCOUNT_TYPE, null)
                .withValue(ContactsContract.RawContacts.ACCOUNT_NAME, null)
                .build());
        ops.add(ContentProviderOperation
                .newInsert(ContactsContract.Data.CONTENT_URI)
                .withValueBackReference(
                        ContactsContract.Data.RAW_CONTACT_ID, 0)
                .withValue(ContactsContract.Data.MIMETYPE,
                        ContactsContract.CommonDataKinds.StructuredName
                                .CONTENT_ITEM_TYPE)
                .withValue(ContactsContract.CommonDataKinds
                        .StructuredName.DISPLAY_NAME, name)
                .build());
        if (!number.isEmpty()) {
            ops.add(ContentProviderOperation
                    .newInsert(ContactsContract.Data.CONTENT_URI)
                    .withValueBackReference(
                            ContactsContract.Data.RAW_CONTACT_ID, 0)
                    .withValue(ContactsContract.Data.MIMETYPE,
                            ContactsContract.CommonDataKinds.Phone
                                    .CONTENT_ITEM_TYPE)
                    .withValue(ContactsContract.CommonDataKinds.Phone
                            .NUMBER, number)
                    .withValue(ContactsContract.CommonDataKinds.Phone
                            .TYPE, ContactsContract.CommonDataKinds
                            .Phone.TYPE_MOBILE)
                    .build());
        }
        android.content.ContentProviderResult[] results = context
                .getContentResolver()
                .applyBatch(ContactsContract.AUTHORITY, ops);
        long rawId = ContentUris.parseId(results[0].uri);
        return new JSONObject().put("route", "api")
                .put("raw_contact_id", rawId)
                .put("name", name).put("number", number);
    }

    /** Ubah nama dan/atau nomor kontak berdasarkan contact_id. */
    public JSONObject update(JSONObject request) throws Exception {
        long contactId = request.getLong("contact_id");
        int updated = 0;
        if (request.has("name")) {
            ContentValues values = new ContentValues();
            values.put(ContactsContract.CommonDataKinds.StructuredName
                    .DISPLAY_NAME, request.getString("name"));
            updated += context.getContentResolver().update(
                    ContactsContract.Data.CONTENT_URI, values,
                    ContactsContract.Data.CONTACT_ID + "=? AND "
                            + ContactsContract.Data.MIMETYPE + "=?",
                    new String[]{String.valueOf(contactId),
                            ContactsContract.CommonDataKinds.StructuredName
                                    .CONTENT_ITEM_TYPE});
        }
        if (request.has("number")) {
            ContentValues values = new ContentValues();
            values.put(ContactsContract.CommonDataKinds.Phone.NUMBER,
                    request.getString("number"));
            updated += context.getContentResolver().update(
                    ContactsContract.Data.CONTENT_URI, values,
                    ContactsContract.Data.CONTACT_ID + "=? AND "
                            + ContactsContract.Data.MIMETYPE + "=?",
                    new String[]{String.valueOf(contactId),
                            ContactsContract.CommonDataKinds.Phone
                                    .CONTENT_ITEM_TYPE});
        }
        if (updated == 0) {
            throw new IllegalArgumentException(
                    "kontak tidak ditemukan atau tidak ada field diubah: "
                            + contactId);
        }
        return new JSONObject().put("route", "api")
                .put("contact_id", contactId).put("updated", updated);
    }

    public JSONObject delete(JSONObject request) throws Exception {
        long contactId = request.getLong("contact_id");
        Uri uri = ContentUris.withAppendedId(
                ContactsContract.Contacts.CONTENT_URI, contactId);
        int deleted = context.getContentResolver()
                .delete(uri, null, null);
        if (deleted == 0) {
            throw new IllegalArgumentException(
                    "kontak tidak ditemukan: " + contactId);
        }
        return new JSONObject().put("route", "api")
                .put("contact_id", contactId).put("deleted", deleted);
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
