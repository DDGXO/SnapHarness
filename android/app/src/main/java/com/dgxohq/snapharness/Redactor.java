package com.dgxohq.snapharness;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/** Mode snapshot teredaksi: struktur tetap, teks pribadi disamarkan. */
public final class Redactor {
    private Redactor() {
    }

    private static final Set<String> SAFE = new HashSet<>(Arrays.asList(
            "cari", "search", "telusuri", "find", "kirim", "send", "instal",
            "install", "pasang", "update", "perbarui", "buka", "open",
            "tutup", "close", "kembali", "back", "berikutnya", "next",
            "sebelumnya", "previous", "selesai", "done", "batal", "cancel",
            "simpan", "save", "hapus", "delete", "tambah", "add", "baru",
            "new", "menu", "lainnya", "more", "pengaturan", "settings",
            "beranda", "home", "foto", "photo", "video", "album", "file",
            "files", "dokumen", "documents", "unduhan", "downloads",
            "kontak", "contacts", "panggilan", "calls", "pesan", "messages",
            "kamera", "camera", "galeri", "gallery", "terbaru", "recent",
            "semua", "all", "favorit", "favorite", "putar", "play", "jeda",
            "pause", "rekam", "record", "izinkan", "allow", "tolak", "deny",
            "setuju", "agree", "ok", "ya", "tidak", "yes", "no"));

    public static String safeText(String value) {
        String text = value == null ? "" : value.trim();
        if (text.isEmpty()) {
            return "";
        }
        String[] words = ElementData.lower(text).split("[^a-z0-9]+");
        boolean any = false;
        for (String word : words) {
            if (word.isEmpty()) {
                continue;
            }
            any = true;
            if (!SAFE.contains(word) && !word.matches("\\d+")) {
                return "[redacted]";
            }
        }
        return any ? text : "[redacted]";
    }

    public static String displayRef(ElementData element, boolean redacted) {
        return redacted ? "@" + element.internalId : element.ref;
    }
}
