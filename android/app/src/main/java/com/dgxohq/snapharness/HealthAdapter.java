package com.dgxohq.snapharness;

import android.content.Context;
import android.os.Build;

import org.json.JSONObject;

/**
 * Health Connect: status, baca langkah/detak/tidur, tulis langkah.
 * API platform Health Connect ada sejak Android 14 (API 34); di
 * bawah itu perintah baca/tulis berhenti dengan error jelas, bukan
 * berpura-pura membaca. Izin per tipe data diberikan manusia di
 * aplikasi Health Connect.
 */
public final class HealthAdapter {
    private final Context context;

    public HealthAdapter(Context context) {
        this.context = context;
    }

    public JSONObject status() throws Exception {
        return new JSONObject()
                .put("route", "api")
                .put("sdk", Build.VERSION.SDK_INT)
                .put("platform_api", Build.VERSION.SDK_INT >= 34)
                .put("health_connect_present",
                        PermissionState.healthConnectPresent(context))
                .put("read_steps", PermissionState.granted(context,
                        "android.permission.health.READ_STEPS"))
                .put("read_heart_rate", PermissionState.granted(context,
                        "android.permission.health.READ_HEART_RATE"))
                .put("read_sleep", PermissionState.granted(context,
                        "android.permission.health.READ_SLEEP"))
                .put("write_steps", PermissionState.granted(context,
                        "android.permission.health.WRITE_STEPS"));
    }

    private void requirePlatform() {
        if (Build.VERSION.SDK_INT < 34) {
            throw new IllegalStateException(
                    "API platform Health Connect butuh Android 14+, "
                            + "perangkat ini API " + Build.VERSION.SDK_INT);
        }
    }

    public JSONObject read(JSONObject request) throws Exception {
        requirePlatform();
        return HealthConnectPlatform.read(context, request);
    }

    public JSONObject writeSteps(JSONObject request) throws Exception {
        requirePlatform();
        return HealthConnectPlatform.writeSteps(context, request);
    }
}
