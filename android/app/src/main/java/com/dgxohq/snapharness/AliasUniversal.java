package com.dgxohq.snapharness;

import java.util.HashMap;
import java.util.Map;

/** Alias universal lintas aplikasi; cermin bagian universal alias.py. */
public final class AliasUniversal {
    private AliasUniversal() {
    }

    private static final Map<String, String> ACTION_LABELS = new HashMap<>();
    private static final String[][] RESOURCE_ALIASES = {
            {"url_bar", "address-bar"}, {"address_bar", "address-bar"},
            {"omnibox", "address-bar"}, {"back_button", "back"},
            {"btn_back", "back"}, {"close_button", "close"},
            {"btn_close", "close"}, {"more_options", "more"},
            {"overflow", "more"}, {"add_button", "add"},
            {"btn_add", "add"}, {"fab_add", "add"},
            {"new_chat", "new-chat"}, {"compose", "compose"},
            {"shutter", "shutter"}, {"capture_button", "shutter"},
            {"switch_camera", "switch-camera"},
            {"flip_camera", "switch-camera"}, {"flash", "flash"},
            {"tab_count", "tabs"}, {"tabs_button", "tabs"},
            {"menu_button", "menu"}, {"settings_button", "settings"},
            {"profile", "profile"}, {"avatar", "profile"},
            {"notification", "notifications"}, {"backspace", "backspace"},
            {"delete_digit", "backspace"}, {"dialpad", "dialpad"},
            {"keypad", "dialpad"}, {"call_button", "call"},
            {"fab_call", "call"}, {"btn_call", "call"},
            {"call_btn", "call"}, {"dial_call", "call"},
            {"voice_call", "call"},
    };

    static {
        put("back", "kembali", "back", "navigasi ke atas", "navigate up");
        put("close", "tutup", "close");
        put("cancel", "batal", "cancel");
        put("save", "simpan", "save");
        put("done", "selesai", "done");
        put("next", "berikutnya", "next", "lanjut");
        put("previous", "sebelumnya", "previous");
        put("add", "tambah", "add");
        put("new", "baru", "new");
        put("edit", "edit", "ubah");
        put("share", "bagikan", "share");
        put("download", "unduh", "download");
        put("upload", "unggah", "upload");
        put("refresh", "segarkan", "refresh");
        put("settings", "pengaturan", "settings");
        put("menu", "menu");
        put("more", "lainnya", "more", "opsi lainnya", "more options");
        put("filter", "filter");
        put("sort", "urutkan", "sort");
        put("favorite", "favorit", "favorite");
        put("play", "putar", "play");
        put("pause", "jeda", "pause");
        put("home", "beranda", "home");
        put("profile", "profil", "profile");
        put("account", "akun", "account");
        put("notifications", "notifikasi", "notifications");
        put("delete", "hapus", "delete");
        put("send", "kirim", "send");
        put("call", "panggil", "panggilan", "call");
        put("allow", "izinkan", "allow");
        put("deny", "tolak", "deny", "jangan izinkan", "don't allow");
        put("ok", "ok");
        put("agree", "setuju", "agree");
        put("clear-all", "hapus semua", "clear all");
        put("open", "buka", "open");
        put("update", "update", "perbarui");
        put("install", "instal", "install", "pasang");
    }

    private static void put(String alias, String... labels) {
        for (String label : labels) {
            ACTION_LABELS.put(label, alias);
        }
    }

    public static String actionLabel(String title) {
        return ACTION_LABELS.getOrDefault(ElementData.lower(title), "");
    }

    public static String packageKind(String packageName, String windowType) {
        String pkg = ElementData.lower(packageName);
        if ("input_method".equals(windowType) || pkg.contains("inputmethod")) {
            return "keyboard";
        }
        if (pkg.contains("systemui")) return "system";
        if (pkg.contains("launcher")) return "launcher";
        if (pkg.equals("com.android.settings") || pkg.endsWith(".settings")) {
            return "settings";
        }
        if (pkg.contains("smart.caller") || pkg.contains("dialer")
                || pkg.contains("contacts")) {
            return "phone";
        }
        if (pkg.contains("gallery") || pkg.contains("photos")) return "gallery";
        if (pkg.contains("filemanager") || pkg.contains("documentsui")) {
            return "files";
        }
        if (pkg.contains("chrome") || pkg.contains("browser")) return "browser";
        if (pkg.contains("camera")) return "camera";
        if (pkg.contains("messaging") || pkg.endsWith(".mms")) return "messages";
        return "";
    }

    private static String leaf(ElementData element) {
        String resource = element.resourceId == null ? "" : element.resourceId;
        int slash = resource.lastIndexOf('/');
        return ElementData.lower(slash >= 0 ? resource.substring(slash + 1) : resource);
    }

    private static String titleOf(ElementData element) {
        String title = element.label().trim();
        if (title.isEmpty() && element.subtitle != null) {
            title = element.subtitle.split("\\n| · ", 2)[0].trim();
        }
        return title;
    }

    private static String shortSlug(String title) {
        String slug = AliasRules.slug(title);
        return slug.equals("item") || slug.matches("e\\d+") ? "" : slug;
    }

    private static String parentSlug(ElementData element) {
        String parent = element.parentRef == null ? "" : element.parentRef;
        int dash = parent.indexOf('-');
        return dash >= 0 ? parent.substring(dash + 1) : "";
    }

    private static String listAlias(ElementData element, String kind) {
        String leaf = leaf(element);
        switch (kind) {
            case "launcher": return "app-grid";
            case "settings": return "settings-list";
            case "phone": return "contact-list";
            case "gallery": return "media-grid";
            case "files": return "file-list";
            case "system": return "notification-list";
            case "messages": return "conversation-list";
            default:
                if (leaf.contains("chat") || leaf.contains("conversation")) {
                    return "chat-list";
                }
                if (leaf.contains("result")) return "results-list";
                return "grid".equals(element.role) || leaf.contains("grid")
                        || leaf.contains("recycler") ? "grid" : "list";
        }
    }

    private static String fieldAlias(ElementData element, String kind) {
        String leaf = leaf(element);
        String text = ElementData.lower(element.label() + " " + element.hint
                + " " + element.subtitle + " " + leaf);
        if (kind.equals("browser") || leaf.contains("url")
                || leaf.contains("address") || leaf.contains("omnibox")) {
            return "address-bar";
        }
        if (element.password || text.contains("password")
                || text.contains("kata sandi")) return "password";
        if (text.contains("email") || text.contains("surel")) return "email";
        if (text.contains("username") || text.contains("nama pengguna")) {
            return "username";
        }
        if (text.contains("phone") || text.contains("telepon")
                || text.contains("nomor hp")) return "phone-number";
        if (text.contains("message") || text.contains("pesan")
                || leaf.equals("entry")) return "message-input";
        if (text.contains("name") || text.contains("nama")) return "name";
        if (text.contains("address") || text.contains("alamat")) return "address";
        return "input";
    }

    private static String rowAlias(ElementData element, String kind, String title) {
        String slug = shortSlug(title);
        String leaf = leaf(element);
        switch (kind) {
            case "launcher": return slug.isEmpty() ? "app-item" : "app-" + slug;
            case "settings": return slug.isEmpty() ? "setting-item" : "setting-" + slug;
            case "phone": return slug.isEmpty() ? "contact-item" : "contact-" + slug;
            case "gallery":
                if (leaf.contains("album")
                        || ElementData.lower(element.subtitle).contains("album")) {
                    return slug.isEmpty() ? "album-item" : "album-" + slug;
                }
                return slug.isEmpty() ? "media-item" : "media-" + slug;
            case "files": {
                boolean folder = leaf.contains("folder")
                        || ElementData.lower(element.subtitle).contains("direktori");
                String prefix = folder ? "folder" : "file";
                return slug.isEmpty() ? prefix + "-item" : prefix + "-" + slug;
            }
            case "browser": return slug.isEmpty() ? "link-item" : "link-" + slug;
            case "messages":
                return slug.isEmpty() ? "conversation-item" : "conversation-" + slug;
            case "system":
                return slug.isEmpty() ? "notification-item" : "notification-" + slug;
            default: return slug.isEmpty() ? "item" : "item-" + slug;
        }
    }

    /** Alias universal, atau kosong bila elemen tidak interaktif. */
    public static String alias(ElementData element, int maxBottom) {
        String kind = packageKind(element.packageName, element.windowType);
        String title = titleOf(element);
        String titleNorm = ElementData.lower(title);
        String leaf = leaf(element);

        if (kind.equals("keyboard") && element.clickable) {
            if (titleNorm.equals("enter") || titleNorm.equals("masuk")) {
                return "key-enter";
            }
            if (titleNorm.equals("hapus") || titleNorm.equals("delete")
                    || leaf.contains("delete")) return "key-delete";
            if (titleNorm.equals("spasi") || titleNorm.equals("space")
                    || leaf.contains("space")) return "key-space";
            if (leaf.contains("shift") || titleNorm.equals("shift")) {
                return "key-shift";
            }
            String slug = shortSlug(title);
            return slug.isEmpty() ? "key" : "key-" + slug;
        }
        if (kind.equals("browser")
                && (leaf.contains("url") || leaf.contains("address")
                || leaf.contains("omnibox"))) {
            return "address-bar";
        }
        if (kind.equals("phone") && element.clickable
                && titleNorm.matches("[0-9*#]([^0-9].*)?")) {
            String digit = titleNorm.substring(0, 1);
            return "digit-" + (digit.equals("*") ? "star"
                    : digit.equals("#") ? "hash" : digit);
        }
        if (element.scrollable && ("list".equals(element.role)
                || "grid".equals(element.role) || "scroll".equals(element.role)
                || "recyclerview".equals(element.role))) {
            return listAlias(element, kind);
        }
        if (element.editable) {
            return fieldAlias(element, kind);
        }
        if (!element.clickable && !element.longClickable) {
            return "";
        }
        String action = actionLabel(title);
        String parentSlug = parentSlug(element);
        if (!action.isEmpty() && !parentSlug.isEmpty()
                && ("install update open delete call send share download")
                .contains(action)) {
            return action + "-" + parentSlug;
        }
        for (String[] pair : RESOURCE_ALIASES) {
            if (leaf.contains(pair[0])) {
                return pair[1];
            }
        }
        if ("switch".equals(element.role)) {
            String slug = shortSlug(title);
            return slug.isEmpty() ? "toggle" : "toggle-" + slug;
        }
        int top = element.bounds.top;
        boolean bottomTabKind = kind.equals("launcher") || kind.equals("phone")
                || kind.equals("gallery") || kind.equals("files")
                || kind.equals("messages") || kind.equals("system")
                || kind.equals("camera");
        if (!title.isEmpty() && ("tab".equals(element.role)
                || (bottomTabKind && maxBottom > 0
                && top >= 0.82 * maxBottom
                && element.bounds.bottom - top <= 220))) {
            String slug = shortSlug(title);
            if (kind.equals("camera")) {
                return slug.isEmpty() ? "mode" : "mode-" + slug;
            }
            return slug.isEmpty() ? "tab" : "tab-" + slug;
        }
        if (kind.equals("camera")) {
            if (!action.isEmpty()) return action;
            if (leaf.contains("shutter") || leaf.contains("capture")) {
                return "shutter";
            }
            String slug = shortSlug(title);
            return slug.isEmpty() ? "camera-control" : "camera-" + slug;
        }
        if ("row".equals(element.role)) {
            return rowAlias(element, kind, title);
        }
        if (!action.isEmpty()) {
            return action;
        }
        String slug = shortSlug(title);
        if (!slug.isEmpty()) {
            if (kind.equals("launcher")) {
                return "app-" + slug;
            }
            if ("image".equals(element.role) || "button".equals(element.role)) {
                return slug;
            }
            return "item-" + slug;
        }
        if ("image".equals(element.role)) return "icon";
        if ("button".equals(element.role)) return "button";
        return "";
    }
}
