package com.dgxohq.snapharness;

import org.json.JSONObject;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Gerbang konfirmasi aksi berdampak. Request sah membawa token nama
 * aksi, misalnya {"cmd":"tap","ref":"@install-x","confirm":"install"}.
 */
public final class ConfirmationGate {
    private ConfirmationGate() {
    }

    private static final Map<String, Set<String>> WORDS = new LinkedHashMap<>();
    private static final Map<String, String[]> RESOURCE_HINTS = new LinkedHashMap<>();

    static {
        WORDS.put("install", set("instal", "install", "pasang", "dapatkan", "get"));
        WORDS.put("update", set("update", "perbarui", "upgrade", "tingkatkan"));
        WORDS.put("delete", set("hapus", "delete", "remove", "buang",
                "uninstall", "copot", "hapus data", "clear data"));
        WORDS.put("send", set("kirim", "send", "kirim pesan", "send message"));
        WORDS.put("call", set("panggil", "call", "telepon", "phone call",
                "panggilan suara", "voice call", "panggilan video", "video call"));
        WORDS.put("pay", set("bayar", "pay", "beli", "buy", "checkout",
                "berlangganan", "subscribe", "purchase"));
        WORDS.put("grant", set("izinkan", "allow", "beri izin", "grant",
                "setujui izin", "allow permission"));
        RESOURCE_HINTS.put("install", new String[]{"install", "get_button", "buy_button"});
        RESOURCE_HINTS.put("update", new String[]{"update", "upgrade"});
        RESOURCE_HINTS.put("delete", new String[]{"delete", "remove", "uninstall", "clear_data"});
        RESOURCE_HINTS.put("send", new String[]{"send", "send_button", "btn_send"});
        RESOURCE_HINTS.put("call", new String[]{"call", "dial", "voice_call", "video_call", "fab_call"});
        RESOURCE_HINTS.put("pay", new String[]{"pay", "buy", "checkout", "subscribe", "purchase"});
        RESOURCE_HINTS.put("grant", new String[]{"allow", "grant", "permission_allow"});
    }

    private static Set<String> set(String... values) {
        return new HashSet<>(Arrays.asList(values));
    }

    private static String leaf(ElementData element) {
        String resource = element.resourceId == null ? "" : element.resourceId;
        int slash = resource.lastIndexOf('/');
        return ElementData.lower(slash >= 0 ? resource.substring(slash + 1) : resource);
    }

    public static String detectedAction(ElementData element) {
        String label = ElementData.lower(element.label());
        String title = label;
        if (title.isEmpty() && element.subtitle != null) {
            title = ElementData.lower(element.subtitle.split("\\n| · ", 2)[0]);
        }
        String alias = ElementData.lower(element.alias);
        String leaf = leaf(element);
        for (Map.Entry<String, Set<String>> entry : WORDS.entrySet()) {
            String action = entry.getKey();
            if (alias.equals(action) || alias.startsWith(action + "-")) {
                return action;
            }
            if (("button".equals(element.role) || "image".equals(element.role)
                    || "tab".equals(element.role))
                    && (entry.getValue().contains(label)
                    || entry.getValue().contains(title))) {
                return action;
            }
            // Play Store menaruh "Instal" di view/text non-klikabel
            // di dalam row klikabel; tap ref itu diteruskan executor
            // ke wadah klikabelnya, jadi label persis tetap digerbang.
            if (("view".equals(element.role) || "text".equals(element.role)
                    || "row".equals(element.role))
                    && entry.getValue().contains(label)) {
                return action;
            }
            if (!element.clickable && !element.longClickable) {
                continue;
            }
            if (!"tab".equals(element.role)) {
                for (String hint : RESOURCE_HINTS.get(action)) {
                    if (leaf.equals(hint)
                            || Arrays.asList(leaf.split("_")).contains(hint)) {
                        return action;
                    }
                }
            }
        }
        return "";
    }

    public static boolean confirmed(JSONObject request, String action) {
        return action.equals(ElementData.lower(request.optString("confirm", "")));
    }
}
