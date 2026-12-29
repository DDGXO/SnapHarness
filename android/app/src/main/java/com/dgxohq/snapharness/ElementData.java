package com.dgxohq.snapharness;

import android.graphics.Rect;

/** Satu elemen snapshot di sisi Android; padanan Element di sh_core. */
public final class ElementData {
    public String ref = "";
    public String internalId = "";
    public String alias = "";
    public String parentRef = "";
    public String parentPath = "";
    public int parentIndex = -1;
    public String packageName = "";
    public int windowId;
    public String windowType = "application";
    public String resourceId = "";
    public String className = "";
    public String role = "";
    public String text = "";
    public String contentDesc = "";
    public String hint = "";
    public String subtitle = "";
    public Rect bounds = new Rect();
    public boolean clickable;
    public boolean longClickable;
    public boolean editable;
    public boolean password;
    public boolean scrollable;
    public boolean focused;
    public boolean enabled = true;
    public boolean checked;
    public boolean selected;

    public String label() {
        return text != null && !text.trim().isEmpty()
                ? text.trim()
                : (contentDesc == null ? "" : contentDesc.trim());
    }

    public String coreKey() {
        return String.join("|",
                packageName, String.valueOf(windowId), lower(windowType),
                lower(resourceId),
                lower(role), lower(text), lower(contentDesc),
                lower(subtitle), lower(parentPath));
    }

    static String lower(String value) {
        return value == null ? "" : value.trim().toLowerCase();
    }
}
