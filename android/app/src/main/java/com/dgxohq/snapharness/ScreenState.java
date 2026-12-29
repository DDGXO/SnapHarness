package com.dgxohq.snapharness;

import android.view.accessibility.AccessibilityNodeInfo;
import android.view.accessibility.AccessibilityWindowInfo;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Keadaan layar dari AccessibilityService: capture, signature, kondisi. */
public final class ScreenState {
    public static final class AccessibilityUnavailable extends Exception {
        AccessibilityUnavailable() {
            super("root aksesibilitas tidak tersedia");
        }
    }

    private final SnapshotService service;
    private final RefRegistry registry;
    private final DeviceState deviceState;

    public ScreenState(SnapshotService service, RefRegistry registry) {
        this.service = service;
        this.registry = registry;
        this.deviceState = new DeviceState(service);
    }

    public DeviceState deviceState() {
        return deviceState;
    }

    /**
     * Semua window interaktif, window aktif/fokus duluan. Keyboard,
     * dialog, shade, dan overlay adalah window terpisah; membaca
     * root aktif saja membuat mereka tidak terlihat agent.
     */
    public List<TreeMapper.WindowRoot> windowRoots() {
        List<TreeMapper.WindowRoot> roots = new ArrayList<>();
        try {
            List<AccessibilityWindowInfo> windows = service.getWindows();
            if (windows != null && !windows.isEmpty()) {
                List<AccessibilityWindowInfo> sorted = new ArrayList<>(windows);
                sorted.sort((a, b) -> {
                    int scoreA = (a.isActive() ? 2 : 0) + (a.isFocused() ? 1 : 0);
                    int scoreB = (b.isActive() ? 2 : 0) + (b.isFocused() ? 1 : 0);
                    if (scoreA != scoreB) {
                        return Integer.compare(scoreB, scoreA);
                    }
                    return Integer.compare(b.getLayer(), a.getLayer());
                });
                for (AccessibilityWindowInfo window : sorted) {
                    AccessibilityNodeInfo root = window.getRoot();
                    if (root != null) {
                        roots.add(new TreeMapper.WindowRoot(
                                root, TreeMapper.windowTypeName(window.getType())));
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (roots.isEmpty()) {
            AccessibilityNodeInfo root = service.getRootInActiveWindow();
            if (root != null) {
                roots.add(new TreeMapper.WindowRoot(root, "application"));
            }
        }
        return roots;
    }

    public List<ElementData> freshElements() throws AccessibilityUnavailable {
        List<TreeMapper.WindowRoot> roots = windowRoots();
        if (roots.isEmpty()) {
            throw new AccessibilityUnavailable();
        }
        return TreeMapper.mapWindows(roots);
    }

    /** Untuk polling transisi: root sesaat hilang bukan vonis akhir. */
    public List<ElementData> freshOrEmpty() {
        try {
            return freshElements();
        } catch (AccessibilityUnavailable unavailable) {
            return new ArrayList<>();
        }
    }

    public boolean rootAvailable() {
        return service.getRootInActiveWindow() != null;
    }

    public String activePackage() {
        AccessibilityNodeInfo root = service.getRootInActiveWindow();
        if (root == null || root.getPackageName() == null) {
            return "";
        }
        return root.getPackageName().toString();
    }

    public int capture(List<ElementData> elements) {
        return registry.capture(elements);
    }

    public String packageOf(List<ElementData> elements) {
        for (ElementData element : elements) {
            if ("application".equals(element.windowType)
                    && !element.packageName.isEmpty()) {
                return element.packageName;
            }
        }
        return elements.isEmpty() ? "" : elements.get(0).packageName;
    }

    public String signatureOf(List<ElementData> elements) {
        // Bounds dan fokus sengaja tidak dihitung: daftar yang bergeser
        // atau fokus yang pindah adalah perubahan ringan, bukan bukti
        // tap mencapai tujuannya.
        StringBuilder builder = new StringBuilder(packageOf(elements))
                .append('|').append(deviceState.signature());
        for (ElementData element : elements) {
            builder.append('\n').append(element.coreKey())
                    .append('|').append(element.enabled)
                    .append('|').append(element.checked)
                    .append('|').append(element.selected);
        }
        return builder.toString();
    }

    public boolean matchesText(ElementData element, String text) {
        return ElementQuery.matchesText(element, text);
    }

    public boolean conditionMet(List<ElementData> elements, JSONObject wait) {
        String text = wait.optString("text", "");
        if (!text.isEmpty()) {
            boolean found = false;
            for (ElementData element : elements) {
                if (matchesText(element, text)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        String pkg = wait.optString("package", "");
        if (!pkg.isEmpty() && !pkg.equals(packageOf(elements))) {
            return false;
        }
        String screen = wait.optString("screen", "");
        if (!screen.isEmpty() && !screen.equals(packageOf(elements))) {
            return false;
        }
        String ref = wait.optString("ref", "");
        if (!ref.isEmpty()) {
            boolean found = false;
            for (ElementData element : elements) {
                if (element.ref.equals(ref)
                        || ("@" + element.internalId).equals(ref)) {
                    found = true;
                    break;
                }
            }
            if (!found) {
                return false;
            }
        }
        for (String key : new String[]{"keyboard", "orientation", "screen", "lock"}) {
            String wanted = wait.optString(key, "");
            if (!wanted.isEmpty()) {
                String actual;
                switch (key) {
                    case "keyboard": actual = deviceState.keyboardState(); break;
                    case "orientation": actual = deviceState.orientationState(); break;
                    case "screen": actual = deviceState.screenState(); break;
                    default: actual = deviceState.lockState(); break;
                }
                if (!wanted.equals(actual)) {
                    return false;
                }
            }
        }
        String gone = wait.optString("gone", "");
        if (!gone.isEmpty()) {
            for (ElementData element : elements) {
                if (element.ref.equals(gone) || matchesText(element, gone)) {
                    return false;
                }
            }
        }
        return true;
    }

    private boolean searchFieldOpen(List<ElementData> elements) {
        for (ElementData element : elements) {
            if (element.editable && element.alias != null
                    && element.alias.startsWith("search")) {
                return true;
            }
        }
        return false;
    }

    /**
     * Perubahan yang relevan untuk tap ini. Mengetuk baris @search
     * yang belum editable hanya berhasil bila field pencarian yang
     * bisa di-fill benar-benar terbuka; gerakan daftar atau fokus
     * saja adalah sukses palsu.
     */
    public boolean meaningfulTapChange(ElementData target,
                                       List<ElementData> before,
                                       List<ElementData> after) {
        if (!packageOf(before).equals(packageOf(after))) {
            return true;
        }
        boolean searchTarget = target.alias != null
                && target.alias.startsWith("search") && !target.editable;
        if (searchTarget) {
            return searchFieldOpen(after);
        }
        if (target.editable) {
            for (ElementData element : after) {
                if (element.ref.equals(target.ref) && element.focused) {
                    return true;
                }
            }
        }
        return !signatureOf(after).equals(signatureOf(before));
    }

    /** Konteks hasil Play Store dan query cocok di header/label/subtitle. */
    public boolean playSearchArrived(List<ElementData> elements, String query) {
        if (!"com.android.vending".equals(packageOf(elements))
                || !AliasRules.playResultsContext(elements)) {
            return false;
        }
        String wanted = ElementData.lower(query);
        for (ElementData element : elements) {
            if (ElementData.lower(element.label()).contains(wanted)
                    || ElementData.lower(element.subtitle).contains(wanted)) {
                return true;
            }
        }
        return false;
    }
}
