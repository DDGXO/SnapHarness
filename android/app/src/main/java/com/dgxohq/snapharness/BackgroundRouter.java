package com.dgxohq.snapharness;

import android.content.Context;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * Router jalur paling tidak mengganggu.
 *
 * Perintah background dikerjakan adapter API berizin, intent
 * lewati-UI, atau mesin lokal SnapHarness, tanpa membuka aplikasi
 * di layar pengguna. Izin yang mati berhenti dengan error
 * permission_required, tidak pernah diam-diam jatuh ke UI.
 * Perintah merusak dan mengirim butuh gerbang konfirmasi.
 * Accessibility foreground tetap milik perintah snapshot @ref yang
 * memang wajib UI, misalnya WhatsApp.
 */
public final class BackgroundRouter {
    private static final Set<String> COMMANDS = new HashSet<>(
            Arrays.asList(
                    "bg_status", "transport_status",
                    "set_alarm", "dismiss_alarm", "enable_alarm",
                    "delete_alarm", "update_alarm", "snooze_alarm",
                    "list_alarms", "next_alarm",
                    "set_timer", "cancel_timer", "pause_timer",
                    "resume_timer", "timer_status", "list_timers",
                    "list_events", "search_events", "create_event",
                    "update_event", "delete_event",
                    "list_contacts", "search_contacts", "create_contact",
                    "update_contact", "delete_contact",
                    "list_sms", "read_sms", "send_sms", "delete_sms",
                    "call", "list_call_log", "delete_call_log",
                    "list_notifications", "dismiss_notification",
                    "notification_action", "reply_notification",
                    "health_status", "read_health", "write_health_steps"));

    /** Perintah yang butuh confirm sama dengan nama perintahnya. */
    private static final Set<String> CONFIRM = new HashSet<>(
            Arrays.asList(
                    "delete_alarm", "delete_event", "delete_contact",
                    "delete_sms", "delete_call_log", "send_sms", "call",
                    "dismiss_notification", "notification_action",
                    "reply_notification", "write_health_steps"));

    private final Context context;
    private final ResponseFactory responses;
    private final AlarmAdapter alarm;
    private final TimerAdapter timer;
    private final CalendarAdapter calendar;
    private final ContactsAdapter contacts;
    private final SmsAdapter sms;
    private final PhoneAdapter phone;
    private final NotificationAdapter notifications;
    private final HealthAdapter health;

    public BackgroundRouter(Context context, ResponseFactory responses) {
        this.context = context;
        this.responses = responses;
        this.alarm = new AlarmAdapter(context);
        this.timer = new TimerAdapter(context);
        this.calendar = new CalendarAdapter(context);
        this.contacts = new ContactsAdapter(context);
        this.sms = new SmsAdapter(context);
        this.phone = new PhoneAdapter(context);
        this.notifications = new NotificationAdapter();
        this.health = new HealthAdapter(context);
    }

    public static boolean isBackground(String cmd) {
        return COMMANDS.contains(cmd);
    }

    private JSONObject permissionError(Object id, String domain)
            throws Exception {
        return responses.error(id, "permission_required",
                "izin background mati untuk " + domain
                        + ", perintah dihentikan tanpa membuka UI")
                .put("domain", domain)
                .put("permission", PermissionState.permissionFor(domain));
    }

    private boolean allowed(String domain) {
        return PermissionState.granted(
                context, PermissionState.permissionFor(domain));
    }

    private int limit(JSONObject request, int fallback) {
        int value = request.optInt("limit", fallback);
        return Math.max(1, Math.min(value, 500));
    }

    private int offset(JSONObject request) {
        return Math.max(0, request.optInt("offset", 0));
    }

    private int daysAhead(JSONObject request) {
        return Math.max(1, Math.min(
                request.optInt("days_ahead", 7), 365));
    }

    public JSONObject handle(Object id, JSONObject request)
            throws Exception {
        String cmd = request.optString("cmd", "");
        if (CONFIRM.contains(cmd)
                && !ConfirmationGate.confirmed(request, cmd)) {
            return responses.error(id, "confirmation_required",
                    cmd + " butuh confirm=\"" + cmd + "\"")
                    .put("action", cmd);
        }
        switch (cmd) {
            case "bg_status":
                return responses.data(id, PermissionState.status(context));
            case "transport_status":
                return responses.data(id, new JSONObject()
                        .put("route", "api")
                        .put("transport_mode",
                                TransportSetting.mode(context))
                        .put("daemon_bind", DaemonServer.activeBind())
                        .put("port", DaemonServer.PORT));
            case "set_alarm":
                return responses.data(id, alarm.setAlarm(request));
            case "dismiss_alarm":
                return responses.data(id, alarm.dismissAlarm(request));
            case "enable_alarm":
                return responses.data(id, alarm.enableAlarm(request));
            case "delete_alarm":
                return responses.data(id, alarm.deleteAlarm(request));
            case "update_alarm":
                return responses.data(id, alarm.updateAlarm(request));
            case "snooze_alarm":
                return responses.data(id, alarm.snoozeAlarm(request));
            case "list_alarms":
                return responses.data(id, alarm.listAlarms());
            case "next_alarm":
                return responses.data(id, alarm.nextAlarm());
            case "set_timer":
                return responses.data(id, timer.setTimer(request));
            case "cancel_timer":
                return responses.data(id, timer.cancelTimer(request));
            case "pause_timer":
                return responses.data(id, timer.pauseTimer(request));
            case "resume_timer":
                return responses.data(id, timer.resumeTimer(request));
            case "timer_status":
                return responses.data(id, timer.timerStatus(request));
            case "list_timers":
                return responses.data(id, timer.listTimers());
            case "list_events":
                if (!allowed("calendar_read")) {
                    return permissionError(id, "calendar_read");
                }
                return responses.data(id, calendar.listEvents(
                        daysAhead(request), limit(request, 20),
                        offset(request)));
            case "search_events":
                if (!allowed("calendar_read")) {
                    return permissionError(id, "calendar_read");
                }
                return responses.data(id, calendar.searchEvents(
                        request.getString("text"), daysAhead(request),
                        limit(request, 20), offset(request)));
            case "create_event":
                if (!allowed("calendar_write")) {
                    return permissionError(id, "calendar_write");
                }
                return responses.data(id, calendar.createEvent(request));
            case "update_event":
                if (!allowed("calendar_write")) {
                    return permissionError(id, "calendar_write");
                }
                return responses.data(id, calendar.updateEvent(request));
            case "delete_event":
                if (!allowed("calendar_write")) {
                    return permissionError(id, "calendar_write");
                }
                return responses.data(id, calendar.deleteEvent(request));
            case "list_contacts":
                if (!allowed("contacts")) {
                    return permissionError(id, "contacts");
                }
                return responses.data(id, contacts.list(
                        limit(request, 100), offset(request)));
            case "search_contacts":
                if (!allowed("contacts")) {
                    return permissionError(id, "contacts");
                }
                return responses.data(id, contacts.search(
                        request.getString("text"), limit(request, 100),
                        offset(request)));
            case "create_contact":
                if (!allowed("contacts_write")) {
                    return permissionError(id, "contacts_write");
                }
                return responses.data(id, contacts.create(request));
            case "update_contact":
                if (!allowed("contacts_write")) {
                    return permissionError(id, "contacts_write");
                }
                return responses.data(id, contacts.update(request));
            case "delete_contact":
                if (!allowed("contacts_write")) {
                    return permissionError(id, "contacts_write");
                }
                return responses.data(id, contacts.delete(request));
            case "list_sms":
                if (!allowed("sms_read")) {
                    return permissionError(id, "sms_read");
                }
                return responses.data(id, sms.list(
                        limit(request, 20), offset(request)));
            case "read_sms":
                if (!allowed("sms_read")) {
                    return permissionError(id, "sms_read");
                }
                return responses.data(id, sms.read(request));
            case "send_sms":
                if (!allowed("sms_send")) {
                    return permissionError(id, "sms_send");
                }
                return responses.data(id, sms.send(
                        request.getString("number"),
                        request.getString("text")));
            case "delete_sms":
                if (!allowed("sms_read")) {
                    return permissionError(id, "sms_read");
                }
                return responses.data(id, sms.delete(request));
            case "call":
                if (!allowed("call")) {
                    return permissionError(id, "call");
                }
                return responses.data(id,
                        phone.call(request.getString("number")));
            case "list_call_log":
                if (!allowed("call_log")) {
                    return permissionError(id, "call_log");
                }
                return responses.data(id, phone.callLog(
                        limit(request, 20), offset(request)));
            case "delete_call_log":
                if (!allowed("call_log_write")) {
                    return permissionError(id, "call_log_write");
                }
                return responses.data(id, phone.deleteCallLog(request));
            case "list_notifications":
            case "dismiss_notification":
            case "notification_action":
            case "reply_notification":
                if (!PermissionState.notificationAccess(context)) {
                    return responses.error(id, "permission_required",
                            "akses notifikasi SnapHarness belum aktif, "
                                    + "perintah dihentikan tanpa membuka UI")
                            .put("domain", "notifications");
                }
                if (cmd.equals("list_notifications")) {
                    return responses.data(id,
                            notifications.list(limit(request, 20)));
                }
                if (cmd.equals("dismiss_notification")) {
                    return responses.data(id,
                            notifications.dismiss(request));
                }
                if (cmd.equals("notification_action")) {
                    return responses.data(id,
                            notifications.action(request));
                }
                return responses.data(id, notifications.reply(request));
            case "health_status":
                return responses.data(id, health.status());
            case "read_health":
                return responses.data(id, health.read(request));
            case "write_health_steps":
                return responses.data(id, health.writeSteps(request));
            default:
                return responses.error(id, "protocol_error",
                        "cmd background tidak dikenal: " + cmd);
        }
    }
}
