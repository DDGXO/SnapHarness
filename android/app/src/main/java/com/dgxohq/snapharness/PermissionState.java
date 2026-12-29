package com.dgxohq.snapharness;

import android.Manifest;
import android.app.AlarmManager;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;

import org.json.JSONObject;

/**
 * Status izin jalur background. Izin runtime tidak pernah diminta
 * sekaligus saat aplikasi dibuka; manusia memberikannya per kelompok
 * dari MainActivity atau pengaturan sistem, perintah background yang
 * izinnya mati berhenti dengan error, bukan membuka UI diam-diam.
 */
public final class PermissionState {
    private PermissionState() {
    }

    public static boolean granted(Context context, String permission) {
        return context.checkSelfPermission(permission)
                == PackageManager.PERMISSION_GRANTED;
    }

    /** Kelompok izin per domain background, nama pendek untuk status. */
    public static String permissionFor(String domain) {
        switch (domain) {
            case "calendar_read":
                return Manifest.permission.READ_CALENDAR;
            case "calendar_write":
                return Manifest.permission.WRITE_CALENDAR;
            case "contacts":
                return Manifest.permission.READ_CONTACTS;
            case "contacts_write":
                return Manifest.permission.WRITE_CONTACTS;
            case "sms_read":
                return Manifest.permission.READ_SMS;
            case "sms_send":
                return Manifest.permission.SEND_SMS;
            case "call":
                return Manifest.permission.CALL_PHONE;
            case "call_log":
                return Manifest.permission.READ_CALL_LOG;
            case "call_log_write":
                return Manifest.permission.WRITE_CALL_LOG;
            default:
                return "";
        }
    }

    /** Akses khusus notifikasi: listener terdaftar di pengaturan. */
    public static boolean notificationAccess(Context context) {
        String enabled = Settings.Secure.getString(
                context.getContentResolver(),
                "enabled_notification_listeners");
        if (enabled == null) {
            return false;
        }
        ComponentName mine = new ComponentName(
                context, ShNotificationListener.class);
        for (String part : enabled.split(":")) {
            if (mine.flattenToString().equals(part)
                    || mine.flattenToShortString().equals(part)) {
                return true;
            }
        }
        return false;
    }

    /** Health Connect tersedia sebagai aplikasi platform di perangkat. */
    public static boolean healthConnectPresent(Context context) {
        try {
            context.getPackageManager().getPackageInfo(
                    "com.google.android.apps.healthdata", 0);
            return true;
        } catch (PackageManager.NameNotFoundException missing) {
            return Build.VERSION.SDK_INT >= 34;
        }
    }

    public static boolean exactAlarmAllowed(Context context) {
        if (Build.VERSION.SDK_INT < 31) {
            return true;
        }
        AlarmManager manager = (AlarmManager) context.getSystemService(
                Context.ALARM_SERVICE);
        return manager != null && manager.canScheduleExactAlarms();
    }

    public static JSONObject status(Context context) throws Exception {
        JSONObject out = new JSONObject();
        String[] domains = {"calendar_read", "calendar_write", "contacts",
                "contacts_write", "sms_read", "sms_send", "call",
                "call_log", "call_log_write"};
        for (String domain : domains) {
            out.put(domain, granted(context, permissionFor(domain)));
        }
        out.put("alarm", granted(context,
                "com.android.alarm.permission.SET_ALARM"));
        out.put("exact_alarm", exactAlarmAllowed(context));
        out.put("notifications", notificationAccess(context));
        out.put("post_notifications", Build.VERSION.SDK_INT < 33
                || granted(context, Manifest.permission.POST_NOTIFICATIONS));
        out.put("health_connect_present", healthConnectPresent(context));
        out.put("health_steps", granted(context,
                "android.permission.health.READ_STEPS"));
        out.put("health_heart_rate", granted(context,
                "android.permission.health.READ_HEART_RATE"));
        out.put("health_sleep", granted(context,
                "android.permission.health.READ_SLEEP"));
        out.put("health_write_steps", granted(context,
                "android.permission.health.WRITE_STEPS"));
        out.put("transport_mode", TransportSetting.mode(context));
        out.put("daemon_bind", DaemonServer.activeBind());
        return out;
    }
}
