package com.dgxohq.snapharness;

import android.content.Context;
import android.health.connect.HealthConnectException;
import android.health.connect.HealthConnectManager;
import android.health.connect.LocalTimeRangeFilter;
import android.health.connect.InsertRecordsResponse;
import android.health.connect.ReadRecordsRequestUsingFilters;
import android.health.connect.ReadRecordsResponse;
import android.health.connect.datatypes.HeartRateRecord;
import android.health.connect.datatypes.Metadata;
import android.health.connect.datatypes.Record;
import android.health.connect.datatypes.SleepSessionRecord;
import android.health.connect.datatypes.StepsRecord;
import android.os.OutcomeReceiver;

import org.json.JSONArray;
import org.json.JSONObject;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Jembatan API platform Health Connect (Android 14+). Kelas ini
 * hanya dimuat sesudah HealthAdapter memastikan SDK >= 34, supaya
 * perangkat lebih lama tidak menyentuh kelas yang tidak ada.
 * Callback async ditunggu dengan batas waktu, daemon tetap sinkron.
 */
public final class HealthConnectPlatform {
    private HealthConnectPlatform() {
    }

    private interface Call<T> {
        void run(OutcomeReceiver<T, HealthConnectException> receiver);
    }

    private static <T> T await(Call<T> call) throws Exception {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicReference<T> result = new AtomicReference<>();
        AtomicReference<Exception> failure = new AtomicReference<>();
        call.run(new OutcomeReceiver<T, HealthConnectException>() {
            @Override
            public void onResult(T value) {
                result.set(value);
                latch.countDown();
            }

            @Override
            public void onError(HealthConnectException error) {
                failure.set(error);
                latch.countDown();
            }
        });
        if (!latch.await(15, TimeUnit.SECONDS)) {
            throw new IllegalStateException(
                    "Health Connect tidak menjawab dalam 15 detik");
        }
        if (failure.get() != null) {
            throw failure.get();
        }
        return result.get();
    }

    private static HealthConnectManager manager(Context context) {
        HealthConnectManager manager = context.getSystemService(
                HealthConnectManager.class);
        if (manager == null) {
            throw new IllegalStateException(
                    "HealthConnectManager tidak tersedia di perangkat ini");
        }
        return manager;
    }

    private static LocalTimeRangeFilter range(JSONObject request) {
        int days = Math.max(1, Math.min(request.optInt("days", 7), 90));
        LocalDateTime end = LocalDateTime.now();
        return new LocalTimeRangeFilter.Builder()
                .setStartTime(end.minusDays(days))
                .setEndTime(end)
                .build();
    }

    private static <T extends Record> List<T> readRecords(
            Context context, Class<T> type, JSONObject request)
            throws Exception {
        ReadRecordsRequestUsingFilters<T> query =
                new ReadRecordsRequestUsingFilters.Builder<>(type)
                        .setTimeRangeFilter(range(request))
                        .setPageSize(Math.max(1, Math.min(
                                request.optInt("limit", 50), 200)))
                        .setAscending(false)
                        .build();
        return HealthConnectPlatform.<ReadRecordsResponse<T>>await(
                receiver -> manager(context).readRecords(
                query, Executors.newSingleThreadExecutor(), receiver))
                .getRecords();
    }

    public static JSONObject read(Context context, JSONObject request)
            throws Exception {
        String type = request.getString("type");
        JSONArray records = new JSONArray();
        switch (type) {
            case "steps":
                for (StepsRecord record : readRecords(
                        context, StepsRecord.class, request)) {
                    records.put(new JSONObject()
                            .put("start_ms",
                                    record.getStartTime().toEpochMilli())
                            .put("end_ms",
                                    record.getEndTime().toEpochMilli())
                            .put("count", record.getCount()));
                }
                break;
            case "heart_rate":
                for (HeartRateRecord record : readRecords(
                        context, HeartRateRecord.class, request)) {
                    JSONArray samples = new JSONArray();
                    for (HeartRateRecord.HeartRateSample sample
                            : record.getSamples()) {
                        samples.put(new JSONObject()
                                .put("bpm", sample.getBeatsPerMinute())
                                .put("time_ms",
                                        sample.getTime().toEpochMilli()));
                    }
                    records.put(new JSONObject()
                            .put("start_ms",
                                    record.getStartTime().toEpochMilli())
                            .put("end_ms",
                                    record.getEndTime().toEpochMilli())
                            .put("samples", samples));
                }
                break;
            case "sleep":
                for (SleepSessionRecord record : readRecords(
                        context, SleepSessionRecord.class, request)) {
                    records.put(new JSONObject()
                            .put("start_ms",
                                    record.getStartTime().toEpochMilli())
                            .put("end_ms",
                                    record.getEndTime().toEpochMilli())
                            .put("title", record.getTitle() == null ? ""
                                    : record.getTitle().toString())
                            .put("stages", record.getStages().size()));
                }
                break;
            default:
                throw new IllegalArgumentException(
                        "type health tidak dikenal: " + type);
        }
        return new JSONObject().put("route", "api")
                .put("type", type).put("records", records);
    }

    public static JSONObject writeSteps(Context context,
                                        JSONObject request)
            throws Exception {
        long count = request.getLong("count");
        long endMs = request.optLong("end_ms", System.currentTimeMillis());
        long startMs = request.optLong("start_ms", endMs - 60_000L);
        Metadata metadata = new Metadata.Builder()
                .setRecordingMethod(
                        Metadata.RECORDING_METHOD_MANUAL_ENTRY)
                .build();
        StepsRecord record = new StepsRecord.Builder(metadata,
                Instant.ofEpochMilli(startMs),
                Instant.ofEpochMilli(endMs), count)
                .setStartZoneOffset(ZoneId.systemDefault().getRules()
                        .getOffset(Instant.ofEpochMilli(startMs)))
                .setEndZoneOffset(ZoneId.systemDefault().getRules()
                        .getOffset(Instant.ofEpochMilli(endMs)))
                .build();
        HealthConnectPlatform.<InsertRecordsResponse>await(
                receiver -> manager(context).insertRecords(
                Collections.<Record>singletonList(record),
                Executors.newSingleThreadExecutor(), receiver));
        return new JSONObject().put("route", "api")
                .put("written", "steps").put("count", count)
                .put("start_ms", startMs).put("end_ms", endMs);
    }
}
