package com.dgxohq.snapharness;

import android.graphics.Rect;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.ArrayList;
import java.util.List;

/** Memetakan AccessibilityNodeInfo menjadi elemen snapshot ringkas. */
public final class TreeMapper {
    private TreeMapper() {
    }

    /** Root satu window aksesibilitas beserta tipenya. */
    public static final class WindowRoot {
        public final AccessibilityNodeInfo root;
        public final String type;

        public WindowRoot(AccessibilityNodeInfo root, String type) {
            this.root = root;
            this.type = type;
        }
    }

    public static String windowTypeName(int type) {
        switch (type) {
            case android.view.accessibility.AccessibilityWindowInfo.TYPE_APPLICATION:
                return "application";
            case android.view.accessibility.AccessibilityWindowInfo.TYPE_INPUT_METHOD:
                return "input_method";
            case android.view.accessibility.AccessibilityWindowInfo.TYPE_SYSTEM:
                return "system";
            case android.view.accessibility.AccessibilityWindowInfo.TYPE_ACCESSIBILITY_OVERLAY:
                return "overlay";
            case android.view.accessibility.AccessibilityWindowInfo.TYPE_SPLIT_SCREEN_DIVIDER:
                return "split_divider";
            default:
                return "unknown";
        }
    }

    public static List<ElementData> map(AccessibilityNodeInfo root) {
        List<WindowRoot> roots = new ArrayList<>();
        if (root != null) {
            roots.add(new WindowRoot(root, "application"));
        }
        return mapWindows(roots);
    }

    /**
     * Petakan semua window interaktif: aplikasi, dialog, keyboard,
     * shade, dan overlay. Tanpa ini keyboard/IME tidak pernah muncul
     * di snapshot karena ia window terpisah dari aplikasi.
     */
    public static List<ElementData> mapWindows(List<WindowRoot> roots) {
        List<ElementData> elements = new ArrayList<>();
        for (WindowRoot window : roots) {
            if (window.root != null) {
                walk(window.root, "", -1, elements, window.type);
            }
        }
        AliasRules.assign(elements);
        return elements;
    }

    private static String roleOf(AccessibilityNodeInfo node) {
        String cls = node.getClassName() == null ? "" : node.getClassName().toString();
        if (cls.contains("EditText")) return "textfield";
        if (cls.contains("Button")) return "button";
        if (cls.contains("RecyclerView") || cls.contains("ListView")) return "list";
        if (cls.contains("GridView")) return "grid";
        if (cls.contains("ScrollView")) return "scroll";
        if (cls.contains("ViewPager")) return "pager";
        if (cls.contains("WebView")) return "webview";
        if (cls.contains("Tab")) return "tab";
        if (cls.contains("SeekBar") || cls.contains("Slider")) return "slider";
        if (cls.contains("Switch") || cls.contains("CheckBox")
                || cls.contains("Toggle") || cls.contains("Radio")) return "switch";
        if (cls.contains("Image")) return "image";
        if (cls.contains("TextView")) return "text";
        if (node.isClickable() && node.getChildCount() > 0) return "row";
        return cls.substring(cls.lastIndexOf('.') + 1).toLowerCase();
    }

    private static String textOf(CharSequence value) {
        return value == null ? ""
                : value.toString().replaceAll("[\\u200B-\\u200D\\uFEFF]", "").trim();
    }

    private static boolean genericChildLabel(String label) {
        switch (ElementData.lower(label)) {
            case "mengobrol":
            case "chat":
            case "tutup":
            case "close":
            case "dismiss":
            case "instal":
            case "install":
            case "pasang":
            case "buka":
            case "open":
                return true;
            default:
                return false;
        }
    }

    private static void collectSubtitle(AccessibilityNodeInfo node, String ownLabel,
                                        List<String> parts, int depth) {
        if (node == null || depth > 4 || parts.size() >= 4) {
            return;
        }
        for (int i = 0; i < node.getChildCount() && parts.size() < 4; i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null || child.isEditable()) {
                continue;
            }
            // Sub-baris klikabel punya judulnya sendiri; jangan diseret
            // ke subtitle wadah di atasnya.
            if (child.isClickable() && child.getChildCount() > 0) {
                continue;
            }
            String label = textOf(child.getText());
            if (label.isEmpty()) {
                // Foto kontak saran WhatsApp klikabel dan namanya ada di
                // content-desc; label generik tombolnya dibuang di bawah.
                label = textOf(child.getContentDescription());
            }
            if (!label.isEmpty() && !label.equals(ownLabel)
                    && !genericChildLabel(label) && !parts.contains(label)) {
                parts.add(label);
            }
            collectSubtitle(child, ownLabel, parts, depth + 1);
        }
    }

    private static String subtitleOf(AccessibilityNodeInfo node, String ownLabel) {
        List<String> parts = new ArrayList<>();
        collectSubtitle(node, ownLabel, parts, 0);
        return String.join(" · ", parts);
    }

    private static void walk(AccessibilityNodeInfo node, String parentPath,
                             int parentIndex, List<ElementData> out,
                             String windowType) {
        if (!node.isVisibleToUser()) {
            return;
        }
        ElementData element = new ElementData();
        element.packageName = textOf(node.getPackageName());
        element.windowId = node.getWindowId();
        element.windowType = windowType;
        element.resourceId = textOf(node.getViewIdResourceName());
        element.className = textOf(node.getClassName());
        element.role = roleOf(node);
        element.text = textOf(node.getText());
        element.contentDesc = textOf(node.getContentDescription());
        element.hint = textOf(node.getHintText());
        element.parentPath = parentPath;
        element.parentIndex = parentIndex;
        element.clickable = node.isClickable();
        element.longClickable = node.isLongClickable();
        element.editable = node.isEditable();
        element.password = node.isPassword();
        element.scrollable = node.isScrollable();
        element.focused = node.isFocused();
        element.enabled = node.isEnabled();
        element.checked = node.isChecked();
        element.selected = node.isSelected();
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        element.bounds = bounds;
        element.subtitle = subtitleOf(node, element.label());

        boolean interactive = element.clickable || element.editable || element.scrollable;
        boolean keep = interactive || !element.label().isEmpty();
        String childPath = parentPath;
        int childParentIndex = parentIndex;
        if (keep) {
            out.add(element);
            childParentIndex = out.size() - 1;
            String ownKey = element.label();
            if (ownKey.isEmpty() && !element.subtitle.isEmpty()) {
                ownKey = element.subtitle.split(" · ", 2)[0];
            }
            if (ownKey.isEmpty()) {
                ownKey = element.resourceId;
            }
            childPath = parentPath.isEmpty() ? ownKey : parentPath + "/" + ownKey;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo child = node.getChild(i);
            if (child == null) {
                continue;
            }
            boolean childInteractive = child.isClickable() || child.isEditable()
                    || child.isScrollable();
            if (keep && interactive && !childInteractive
                    && !textOf(child.getText()).isEmpty()) {
                continue; // sudah masuk subtitle induk
            }
            walk(child, childPath, childParentIndex, out, windowType);
        }
    }

    private static final int MAX_RENDER_TEXT = 120;

    /**
     * Escape dan batasi label/subtitle untuk render satu baris:
     * newline dan tanda kutip di-escape, teks panjang dipotong
     * dengan penanda ….
     */
    static String quoteText(String value) {
        String text = value == null ? "" : value;
        if (text.length() > MAX_RENDER_TEXT) {
            text = text.substring(0, MAX_RENDER_TEXT - 1) + "…";
        }
        return text.replace("\\", "\\\\")
                .replace("\"", "\\\"")
                .replace("\n", "\\n")
                .replace("\r", "\\r")
                .replace("\t", "\\t");
    }

    public static String render(String packageName, int generation,
                                String session, List<ElementData> elements) {
        return render(packageName, generation, session, elements, "", false);
    }

    public static String render(String packageName, int generation,
                                String session, List<ElementData> elements,
                                String stateSuffix, boolean redacted) {
        StringBuilder builder = new StringBuilder();
        builder.append("layar: ").append(packageName)
                .append(" gen=").append(generation)
                .append(" session=").append(session);
        if (stateSuffix != null && !stateSuffix.isEmpty()) {
            builder.append(stateSuffix);
        }
        if (redacted) {
            builder.append(" redacted=true");
        }
        java.util.Map<String, ElementData> byRef = new java.util.HashMap<>();
        for (ElementData element : elements) {
            byRef.put(element.ref, element);
        }
        for (ElementData element : elements) {
            String label = element.password ? "[redacted]" : element.label();
            String subtitle = element.subtitle;
            if (redacted) {
                label = Redactor.safeText(label);
                subtitle = Redactor.safeText(subtitle);
            }
            builder.append("\n").append(Redactor.displayRef(element, redacted))
                    .append(" ").append(element.role).append(" \"")
                    .append(quoteText(label)).append("\"");
            if (!subtitle.isEmpty()) {
                builder.append(" sub=\"").append(quoteText(subtitle)).append("\"");
            }
            if (!element.parentRef.isEmpty()) {
                ElementData parent = byRef.get(element.parentRef);
                builder.append(" parent=").append(parent == null
                        ? element.parentRef
                        : Redactor.displayRef(parent, redacted));
            }
            if (element.windowType != null
                    && !element.windowType.equals("application")) {
                builder.append(" win=").append(element.windowType);
            }
            if (!redacted && element.resourceId != null
                    && !element.resourceId.isEmpty()) {
                String leaf = element.resourceId;
                int slash = leaf.lastIndexOf('/');
                if (slash >= 0) {
                    leaf = leaf.substring(slash + 1);
                }
                if (!leaf.isEmpty()) {
                    builder.append(" res=").append(leaf);
                }
            }
            if (element.focused) builder.append(" focused");
            if (!element.enabled) builder.append(" disabled");
            if (element.checked) builder.append(" checked");
            if (element.selected) builder.append(" selected");
            if (element.password) builder.append(" password");
            List<String> actions = new ArrayList<>();
            if (element.clickable) actions.add("tap");
            if (element.longClickable) actions.add("longpress");
            if (element.editable) actions.add("fill");
            if (element.scrollable) {
                actions.add("scroll");
                actions.add("swipe");
            }
            if (!actions.isEmpty()) {
                builder.append(" [").append(String.join(",", actions)).append("]");
            }
        }
        return builder.toString();
    }
}
