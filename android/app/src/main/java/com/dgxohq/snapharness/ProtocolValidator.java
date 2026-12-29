package com.dgxohq.snapharness;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Set;

/** Validasi request protokol; cermin sh_core/protocol.py. */
public final class ProtocolValidator {
    private ProtocolValidator() {
    }

    private static final Set<String> COMMANDS = new HashSet<>(Arrays.asList(
            "snapshot", "health", "open_app", "open_search", "open_url",
            "find", "tap", "longpress", "fill", "scroll", "swipe",
            "scroll_until", "find_and_tap", "back", "home", "shade",
            "recents", "quick_settings", "orientation", "wait_for",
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
    private static final Set<String> REF_COMMANDS = new HashSet<>(Arrays.asList(
            "tap", "longpress", "fill", "scroll"));
    private static final Set<String> DIRECTIONS = new HashSet<>(Arrays.asList(
            "down", "up", "left", "right"));
    private static final Set<String> WAIT_KEYS = new HashSet<>(Arrays.asList(
            "text", "package", "ref", "screen", "gone",
            "keyboard", "orientation", "lock"));

    private static boolean nonBlankString(Object value) {
        return value instanceof String && !((String) value).trim().isEmpty();
    }

    /** Mengembalikan pesan error, atau null bila request sah. */
    public static String validate(JSONObject request) {
        Object cmdValue = request.opt("cmd");
        if (!(cmdValue instanceof String) || !COMMANDS.contains(cmdValue)) {
            return "cmd tidak dikenal: " + cmdValue;
        }
        String cmd = (String) cmdValue;
        if (request.has("session") && !(request.opt("session") instanceof String)) {
            return "session harus teks";
        }
        if (request.has("redacted")
                && !(request.opt("redacted") instanceof Boolean)) {
            return "redacted harus boolean";
        }
        if (request.has("confirm")
                && !(request.opt("confirm") instanceof String)) {
            return "confirm harus teks nama aksi";
        }
        if (request.has("gen")) {
            Object gen = request.opt("gen");
            if (!(gen instanceof Number)
                    || ((Number) gen).doubleValue()
                            != Math.floor(((Number) gen).doubleValue())) {
                return "gen harus bilangan bulat";
            }
        }
        if (REF_COMMANDS.contains(cmd)) {
            Object ref = request.opt("ref");
            if (!(ref instanceof String) || !((String) ref).startsWith("@")
                    || ((String) ref).length() < 2) {
                return cmd + " butuh ref diawali @";
            }
        }
        if (cmd.equals("fill")) {
            if (!request.has("text") || !(request.opt("text") instanceof String)) {
                return "fill butuh text";
            }
            if (request.has("submit")
                    && !(request.opt("submit") instanceof Boolean)) {
                return "submit harus boolean";
            }
        }
        if ((cmd.equals("find_and_tap") || cmd.equals("scroll_until"))
                && !nonBlankString(request.opt("text"))) {
            return cmd + " butuh text non-kosong";
        }
        if (cmd.equals("find") || cmd.equals("find_and_tap")
                || cmd.equals("scroll_until")) {
            for (String key : new String[]{"role", "resource", "action", "package"}) {
                if (request.has(key) && !nonBlankString(request.opt(key))) {
                    return key + " harus teks non-kosong";
                }
            }
            if (request.has("exact")
                    && !(request.opt("exact") instanceof Boolean)) {
                return "exact harus boolean";
            }
            if (request.has("clickable")
                    && !(request.opt("clickable") instanceof Boolean)) {
                return "clickable harus boolean";
            }
        }
        if (cmd.equals("find")
                && !request.has("text") && !request.has("role")
                && !request.has("resource") && !request.has("action")
                && !request.has("package")) {
            return "find butuh text/role/resource/action/package";
        }
        if (cmd.equals("swipe")) {
            if (request.has("direction")
                    && !DIRECTIONS.contains(request.opt("direction"))) {
                return "direction tidak valid";
            }
            if (request.has("ref")) {
                Object ref = request.opt("ref");
                if (!(ref instanceof String)
                        || !((String) ref).startsWith("@")) {
                    return "swipe ref harus diawali @";
                }
            }
        }
        if (cmd.equals("open_url")) {
            if (!nonBlankString(request.opt("url"))) {
                return "open_url butuh url non-kosong";
            }
            String url = request.optString("url", "");
            if (!url.startsWith("https://") && !url.startsWith("http://")) {
                return "open_url hanya http/https";
            }
            if (request.has("target")
                    && !nonBlankString(request.opt("target"))) {
                return "target harus teks non-kosong";
            }
        }
        if (cmd.equals("open_app") && !nonBlankString(request.opt("target"))) {
            return "open_app butuh target non-kosong";
        }
        if (cmd.equals("open_search")) {
            Object target = request.opt("target");
            if (!nonBlankString(target)) {
                return "open_search butuh target non-kosong";
            }
            String normalized = ((String) target).trim().toLowerCase();
            if (!normalized.equals("playstore")
                    && !normalized.equals("play store")
                    && !normalized.equals("com.android.vending")) {
                return "open_search target tidak dikenal: " + target;
            }
            if (!nonBlankString(request.opt("text"))) {
                return "open_search butuh text non-kosong";
            }
        }
        if ((cmd.equals("scroll") || cmd.equals("scroll_until"))
                && request.has("direction")
                && !DIRECTIONS.contains(request.opt("direction"))) {
            return "direction tidak valid";
        }
        String bgError = validateBackground(cmd, request);
        if (bgError != null) {
            return bgError;
        }
        if (request.has("wait")) {
            String waitError = validateWait(request.opt("wait"));
            if (waitError != null) {
                return waitError;
            }
        } else if (cmd.equals("wait_for")) {
            return "wait_for butuh wait berupa object non-kosong";
        }
        return null;
    }


    /** Validasi field perintah background. */
    private static boolean intIn(JSONObject request, String key,
                                 int low, int high) {
        Object value = request.opt(key);
        return value instanceof Number
                && ((Number) value).doubleValue()
                        == Math.floor(((Number) value).doubleValue())
                && ((Number) value).intValue() >= low
                && ((Number) value).intValue() <= high;
    }

    private static String validateBackground(String cmd,
                                             JSONObject request) {
        for (String key : new String[]{"limit", "offset", "days_ahead",
                "days"}) {
            if (request.has(key) && !intIn(request, key, 0, 100000)) {
                return key + " harus bilangan bulat non-negatif";
            }
        }
        switch (cmd) {
            case "set_alarm":
                if (!intIn(request, "hour", 0, 23)) {
                    return "set_alarm butuh hour 0-23";
                }
                if (request.has("minute")
                        && !intIn(request, "minute", 0, 59)) {
                    return "set_alarm minute harus 0-59";
                }
                return validateDays(request);
            case "dismiss_alarm":
            case "enable_alarm":
            case "delete_alarm":
            case "update_alarm":
                if (!nonBlankString(request.opt("id"))
                        && !intIn(request, "hour", 0, 23)) {
                    return cmd + " butuh id atau hour 0-23";
                }
                if (request.has("minute")
                        && !intIn(request, "minute", 0, 59)) {
                    return cmd + " minute harus 0-59";
                }
                if (request.has("new_hour")
                        && !intIn(request, "new_hour", 0, 23)) {
                    return "update_alarm new_hour harus 0-23";
                }
                if (request.has("new_minute")
                        && !intIn(request, "new_minute", 0, 59)) {
                    return "update_alarm new_minute harus 0-59";
                }
                return validateDays(request);
            case "snooze_alarm":
                return !request.has("minutes")
                        || intIn(request, "minutes", 1, 120) ? null
                        : "snooze_alarm minutes harus 1-120";
            case "set_timer":
                return intIn(request, "seconds", 1, 604800) ? null
                        : "set_timer butuh seconds positif";
            case "create_event":
                if (!nonBlankString(request.opt("title"))) {
                    return "create_event butuh title non-kosong";
                }
                if (!(request.opt("start_ms") instanceof Number)
                        || !(request.opt("end_ms") instanceof Number)) {
                    return "create_event butuh start_ms dan end_ms";
                }
                return null;
            case "update_event":
            case "delete_event":
                return request.opt("event_id") instanceof Number ? null
                        : cmd + " butuh event_id";
            case "search_events":
            case "search_contacts":
                return nonBlankString(request.opt("text")) ? null
                        : cmd + " butuh text non-kosong";
            case "create_contact":
                return nonBlankString(request.opt("name")) ? null
                        : "create_contact butuh name non-kosong";
            case "update_contact":
            case "delete_contact":
                return request.opt("contact_id") instanceof Number ? null
                        : cmd + " butuh contact_id";
            case "read_sms":
                return request.opt("sms_id") instanceof Number
                        || nonBlankString(request.opt("text")) ? null
                        : "read_sms butuh sms_id atau text";
            case "delete_sms":
                return request.opt("sms_id") instanceof Number ? null
                        : "delete_sms butuh sms_id";
            case "send_sms":
                if (!nonBlankString(request.opt("number"))) {
                    return "send_sms butuh number non-kosong";
                }
                return request.opt("text") instanceof String ? null
                        : "send_sms butuh text";
            case "call":
                return nonBlankString(request.opt("number")) ? null
                        : "call butuh number non-kosong";
            case "delete_call_log":
                return request.opt("call_id") instanceof Number
                        || Boolean.TRUE.equals(request.opt("all")) ? null
                        : "delete_call_log butuh call_id atau all=true";
            case "dismiss_notification":
            case "reply_notification":
                if (!nonBlankString(request.opt("key"))) {
                    return cmd + " butuh key non-kosong";
                }
                return cmd.equals("reply_notification")
                        && !nonBlankString(request.opt("text"))
                        ? "reply_notification butuh text non-kosong" : null;
            case "notification_action":
                if (!nonBlankString(request.opt("key"))) {
                    return "notification_action butuh key non-kosong";
                }
                return request.has("action_index")
                        || nonBlankString(request.opt("action_title"))
                        ? null
                        : "notification_action butuh action_index "
                                + "atau action_title";
            case "read_health": {
                Object type = request.opt("type");
                return "steps".equals(type) || "heart_rate".equals(type)
                        || "sleep".equals(type) ? null
                        : "read_health type harus steps/heart_rate/sleep";
            }
            case "write_health_steps":
                return request.opt("count") instanceof Number
                        && ((Number) request.opt("count")).longValue() > 0
                        ? null : "write_health_steps butuh count positif";
            default:
                return null;
        }
    }

    private static String validateDays(JSONObject request) {
        if (!request.has("days")) {
            return null;
        }
        Object days = request.opt("days");
        if (!(days instanceof org.json.JSONArray)) {
            return "days harus array hari 1-7";
        }
        org.json.JSONArray array = (org.json.JSONArray) days;
        for (int i = 0; i < array.length(); i++) {
            Object day = array.opt(i);
            if (!(day instanceof Number)
                    || ((Number) day).intValue() < 1
                    || ((Number) day).intValue() > 7) {
                return "days harus array hari 1-7";
            }
        }
        return null;
    }

    private static String validateWait(Object waitValue) {
        if (!(waitValue instanceof JSONObject)) {
            return "wait harus object";
        }
        JSONObject wait = (JSONObject) waitValue;
        if (wait.length() == 0) {
            return "wait harus object non-kosong";
        }
        Iterator<String> keys = wait.keys();
        while (keys.hasNext()) {
            String key = keys.next();
            if (!WAIT_KEYS.contains(key)) {
                return "kunci wait tidak dikenal: " + key;
            }
            Object value = wait.opt(key);
            if (!nonBlankString(value)) {
                return "wait." + key + " harus teks non-kosong";
            }
            if (key.equals("ref") && !((String) value).startsWith("@")) {
                return "wait.ref harus diawali @";
            }
        }
        return null;
    }
}
