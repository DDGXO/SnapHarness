package com.dgxohq.snapharness;

import android.content.ContentUris;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.net.Uri;
import android.provider.CalendarContract;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.TimeZone;

/** Kalender lewat ContentProvider, tanpa membuka aplikasi Kalender. */
public final class CalendarAdapter {
    private final Context context;

    public CalendarAdapter(Context context) {
        this.context = context;
    }

    public JSONObject listEvents(int daysAhead, int limit, int offset)
            throws Exception {
        return queryInstances(daysAhead, limit, offset, null);
    }

    public JSONObject searchEvents(String text, int daysAhead, int limit,
                                   int offset) throws Exception {
        return queryInstances(daysAhead, limit, offset, text);
    }

    private JSONObject queryInstances(int daysAhead, int limit, int offset,
                                      String text) throws Exception {
        long now = System.currentTimeMillis();
        long end = now + daysAhead * 24L * 60 * 60 * 1000;
        Uri.Builder builder = CalendarContract.Instances.CONTENT_URI
                .buildUpon();
        ContentUris.appendId(builder, now);
        ContentUris.appendId(builder, end);
        String[] projection = {
                CalendarContract.Instances.EVENT_ID,
                CalendarContract.Instances.TITLE,
                CalendarContract.Instances.BEGIN,
                CalendarContract.Instances.END,
                CalendarContract.Instances.EVENT_LOCATION,
                CalendarContract.Instances.DESCRIPTION};
        String selection = text == null ? null
                : CalendarContract.Instances.TITLE + " LIKE ?";
        String[] args = text == null ? null
                : new String[]{"%" + text + "%"};
        JSONArray events = new JSONArray();
        int skipped = 0;
        int total = 0;
        try (Cursor cursor = context.getContentResolver().query(
                builder.build(), projection, selection, args,
                CalendarContract.Instances.BEGIN + " ASC")) {
            while (cursor != null && cursor.moveToNext()) {
                total++;
                if (skipped < offset) {
                    skipped++;
                    continue;
                }
                if (events.length() >= limit) {
                    continue;
                }
                events.put(new JSONObject()
                        .put("event_id", cursor.getLong(0))
                        .put("title", orEmpty(cursor.getString(1)))
                        .put("begin_ms", cursor.getLong(2))
                        .put("end_ms", cursor.getLong(3))
                        .put("location", orEmpty(cursor.getString(4)))
                        .put("description", orEmpty(cursor.getString(5))));
            }
        }
        return new JSONObject().put("route", "api")
                .put("events", events).put("total", total)
                .put("offset", offset);
    }

    public JSONObject createEvent(JSONObject request) throws Exception {
        long calendarId = firstWritableCalendar();
        if (calendarId < 0) {
            throw new IllegalStateException(
                    "tidak ada kalender yang bisa ditulis");
        }
        ContentValues values = new ContentValues();
        values.put(CalendarContract.Events.CALENDAR_ID, calendarId);
        values.put(CalendarContract.Events.TITLE,
                request.getString("title"));
        values.put(CalendarContract.Events.DTSTART,
                request.getLong("start_ms"));
        values.put(CalendarContract.Events.DTEND,
                request.getLong("end_ms"));
        values.put(CalendarContract.Events.EVENT_TIMEZONE,
                TimeZone.getDefault().getID());
        String description = request.optString("description", "");
        if (!description.isEmpty()) {
            values.put(CalendarContract.Events.DESCRIPTION, description);
        }
        String location = request.optString("location", "");
        if (!location.isEmpty()) {
            values.put(CalendarContract.Events.EVENT_LOCATION, location);
        }
        Uri uri = context.getContentResolver().insert(
                CalendarContract.Events.CONTENT_URI, values);
        if (uri == null) {
            throw new IllegalStateException("event gagal dibuat");
        }
        return new JSONObject().put("route", "api")
                .put("event_id", ContentUris.parseId(uri))
                .put("title", request.getString("title"));
    }

    /** Ubah field event yang diberikan saja. */
    public JSONObject updateEvent(JSONObject request) throws Exception {
        long eventId = request.getLong("event_id");
        ContentValues values = new ContentValues();
        if (request.has("title")) {
            values.put(CalendarContract.Events.TITLE,
                    request.getString("title"));
        }
        if (request.has("start_ms")) {
            values.put(CalendarContract.Events.DTSTART,
                    request.getLong("start_ms"));
        }
        if (request.has("end_ms")) {
            values.put(CalendarContract.Events.DTEND,
                    request.getLong("end_ms"));
        }
        if (request.has("description")) {
            values.put(CalendarContract.Events.DESCRIPTION,
                    request.optString("description", ""));
        }
        if (request.has("location")) {
            values.put(CalendarContract.Events.EVENT_LOCATION,
                    request.optString("location", ""));
        }
        if (values.size() == 0) {
            throw new IllegalArgumentException(
                    "update_event butuh field yang diubah");
        }
        Uri uri = ContentUris.withAppendedId(
                CalendarContract.Events.CONTENT_URI, eventId);
        int updated = context.getContentResolver()
                .update(uri, values, null, null);
        if (updated == 0) {
            throw new IllegalArgumentException(
                    "event tidak ditemukan: " + eventId);
        }
        return new JSONObject().put("route", "api")
                .put("event_id", eventId).put("updated", updated);
    }

    public JSONObject deleteEvent(JSONObject request) throws Exception {
        long eventId = request.getLong("event_id");
        Uri uri = ContentUris.withAppendedId(
                CalendarContract.Events.CONTENT_URI, eventId);
        int deleted = context.getContentResolver()
                .delete(uri, null, null);
        if (deleted == 0) {
            throw new IllegalArgumentException(
                    "event tidak ditemukan: " + eventId);
        }
        return new JSONObject().put("route", "api")
                .put("event_id", eventId).put("deleted", deleted);
    }

    private long firstWritableCalendar() {
        String[] projection = {CalendarContract.Calendars._ID};
        String selection = CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
                + " >= " + CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR;
        try (Cursor cursor = context.getContentResolver().query(
                CalendarContract.Calendars.CONTENT_URI, projection,
                selection, null, null)) {
            if (cursor != null && cursor.moveToFirst()) {
                return cursor.getLong(0);
            }
        }
        return -1;
    }

    private static String orEmpty(String value) {
        return value == null ? "" : value;
    }
}
