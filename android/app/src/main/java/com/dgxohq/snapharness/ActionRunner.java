package com.dgxohq.snapharness;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.graphics.Path;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.accessibility.AccessibilityNodeInfo;

import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/** Eksekusi aksi semantik; gesture bounds hanya fallback internal. */
public final class ActionRunner {
    public enum FillResult {
        OK,
        FAILED,
        READBACK_MISMATCH,
        SUBMIT_FAILED
    }

    private final AccessibilityService service;

    public ActionRunner(AccessibilityService service) {
        this.service = service;
    }

    private AccessibilityNodeInfo findLive(AccessibilityNodeInfo node,
                                           ElementData target,
                                           boolean ignoreText) {
        if (node == null || !node.isVisibleToUser()) {
            return null;
        }
        Rect bounds = new Rect();
        node.getBoundsInScreen(bounds);
        String resource = node.getViewIdResourceName() == null
                ? "" : node.getViewIdResourceName();
        String text = node.getText() == null ? "" : node.getText().toString().trim();
        String desc = node.getContentDescription() == null
                ? "" : node.getContentDescription().toString().trim();
        String cls = node.getClassName() == null
                ? "" : node.getClassName().toString();
        String pkg = node.getPackageName() == null
                ? "" : node.getPackageName().toString();
        boolean same = resource.equals(target.resourceId)
                && (ignoreText || text.equals(target.text))
                && (ignoreText || desc.equals(target.contentDesc))
                && cls.equals(target.className)
                && pkg.equals(target.packageName)
                && node.isClickable() == target.clickable
                && node.isEditable() == target.editable
                && node.isScrollable() == target.scrollable
                && Math.abs(bounds.centerX() - target.bounds.centerX()) <= 40
                && Math.abs(bounds.centerY() - target.bounds.centerY()) <= 80;
        if (same) {
            return node;
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findLive(node.getChild(i), target, ignoreText);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    private AccessibilityNodeInfo live(ElementData target) {
        return live(target, false);
    }

    /** Node yang sama sesudah teksnya berubah oleh fill. */
    private AccessibilityNodeInfo liveAfterFill(ElementData target) {
        return live(target, true);
    }

    /** Cari node di semua window interaktif, bukan root aktif saja. */
    private AccessibilityNodeInfo live(ElementData target, boolean ignoreText) {
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> windows =
                    service.getWindows();
            if (windows != null) {
                for (android.view.accessibility.AccessibilityWindowInfo window : windows) {
                    AccessibilityNodeInfo found = findLive(
                            window.getRoot(), target, ignoreText);
                    if (found != null) {
                        return found;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return findLive(service.getRootInActiveWindow(), target, ignoreText);
    }

    /**
     * Gesture ditunggu callback completed/cancelled-nya dengan
     * timeout; dispatch yang diterima sistem bukan bukti selesai.
     */
    private boolean dispatchGesture(Path path, long durationMs) {
        GestureDescription gesture = new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(
                        path, 0, durationMs))
                .build();
        CountDownLatch done = new CountDownLatch(1);
        boolean[] completed = {false};
        AccessibilityService.GestureResultCallback callback =
                new AccessibilityService.GestureResultCallback() {
                    @Override
                    public void onCompleted(GestureDescription description) {
                        completed[0] = true;
                        done.countDown();
                    }

                    @Override
                    public void onCancelled(GestureDescription description) {
                        completed[0] = false;
                        done.countDown();
                    }
                };
        boolean dispatched = service.dispatchGesture(
                gesture, callback, new Handler(Looper.getMainLooper()));
        if (!dispatched) {
            return false;
        }
        try {
            return done.await(2, TimeUnit.SECONDS) && completed[0];
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    public boolean gestureTap(ElementData target) {
        Path path = new Path();
        path.moveTo(target.bounds.centerX(), target.bounds.centerY());
        return dispatchGesture(path, 60);
    }

    /** ACTION_CLICK pada node atau ancestor klikabel terdekat. */
    public boolean semanticTap(ElementData target) {
        AccessibilityNodeInfo node = live(target);
        while (node != null) {
            if (node.isClickable()
                    && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) {
                return true;
            }
            node = node.getParent();
        }
        return false;
    }

    public boolean tap(ElementData target) {
        return semanticTap(target) || gestureTap(target);
    }

    public boolean longpress(ElementData target) {
        AccessibilityNodeInfo node = live(target);
        if (node != null
                && node.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)) {
            return true;
        }
        Path path = new Path();
        path.moveTo(target.bounds.centerX(), target.bounds.centerY());
        return dispatchGesture(path, 650);
    }

    /**
     * Sebagian aplikasi menyisipkan zero-width space di depan teks
     * field pencarian; trim() tidak membuangnya, jadi readback harus
     * menormalisasi karakter tak terlihat sebelum membandingkan.
     */
    static String normalizeFillText(String value) {
        if (value == null) {
            return "";
        }
        return value.replaceAll("[\\u200B-\\u200D\\uFEFF]", "")
                .replaceAll("\\s+", " ")
                .trim();
    }

    private boolean readbackMatches(ElementData target, String text) {
        for (int i = 0; i < 5; i++) {
            AccessibilityNodeInfo node = liveAfterFill(target);
            if (node != null) {
                String actual = node.getText() == null
                        ? "" : node.getText().toString();
                String desc = node.getContentDescription() == null
                        ? "" : node.getContentDescription().toString();
                String wanted = normalizeFillText(text);
                if (normalizeFillText(actual).equals(wanted)
                        || normalizeFillText(desc).equals(wanted)
                        || normalizeFillText(actual).contains(wanted)
                        || normalizeFillText(desc).contains(wanted)) {
                    return true;
                }
            }
            // Browser: teks masuk tetapi address bar menampilkan saran
            // persis; itu bukti fill, bukan READBACK_MISMATCH.
            if (suggestionNode(text) != null) {
                return true;
            }
            try {
                Thread.sleep(100);
            } catch (InterruptedException error) {
                Thread.currentThread().interrupt();
                return false;
            }
        }
        return false;
    }

    /** Saran klikabel yang teksnya persis query fill. */
    public AccessibilityNodeInfo suggestionNode(String text) {
        String wanted = normalizeFillText(text);
        try {
            java.util.List<android.view.accessibility.AccessibilityWindowInfo> windows =
                    service.getWindows();
            if (windows != null) {
                for (android.view.accessibility.AccessibilityWindowInfo window : windows) {
                    AccessibilityNodeInfo found = findSuggestion(
                            window.getRoot(), wanted);
                    if (found != null) {
                        return found;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        return findSuggestion(service.getRootInActiveWindow(), wanted);
    }

    private AccessibilityNodeInfo findSuggestion(
            AccessibilityNodeInfo node, String wanted) {
        if (node == null || !node.isVisibleToUser()) {
            return null;
        }
        String text = node.getText() == null ? "" : node.getText().toString();
        String desc = node.getContentDescription() == null
                ? "" : node.getContentDescription().toString();
        boolean editable = node.isEditable();
        if (!editable && (normalizeFillText(text).equals(wanted)
                || normalizeFillText(desc).equals(wanted))) {
            AccessibilityNodeInfo current = node;
            while (current != null) {
                if (current.isClickable()) {
                    return current;
                }
                current = current.getParent();
            }
        }
        for (int i = 0; i < node.getChildCount(); i++) {
            AccessibilityNodeInfo found = findSuggestion(node.getChild(i), wanted);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    public boolean tapSuggestion(String text) {
        AccessibilityNodeInfo node = suggestionNode(text);
        return node != null
                && node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
    }

    private boolean pasteFill(AccessibilityNodeInfo node, String text) {
        ClipboardManager clipboard = (ClipboardManager) service
                .getSystemService(Context.CLIPBOARD_SERVICE);
        if (clipboard == null) {
            return false;
        }
        ClipData previous = null;
        try {
            previous = clipboard.getPrimaryClip();
        } catch (Exception ignored) {
        }
        boolean pasted;
        try {
            clipboard.setPrimaryClip(ClipData.newPlainText("sh-fill", text));
            Bundle clear = new Bundle();
            clear.putCharSequence(
                    AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, "");
            node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, clear);
            pasted = node.performAction(AccessibilityNodeInfo.ACTION_PASTE);
        } finally {
            // Clipboard lama pengguna dipulihkan; bila tadinya kosong,
            // clipboard dibersihkan dari teks fill.
            try {
                if (previous != null) {
                    clipboard.setPrimaryClip(previous);
                } else if (android.os.Build.VERSION.SDK_INT
                        >= android.os.Build.VERSION_CODES.P) {
                    clipboard.clearPrimaryClip();
                } else {
                    clipboard.setPrimaryClip(ClipData.newPlainText("", ""));
                }
            } catch (Exception ignored) {
            }
        }
        return pasted;
    }

    public FillResult fill(ElementData target, String text, boolean submit) {
        AccessibilityNodeInfo node = live(target);
        if (node == null || !node.isEditable()) {
            return FillResult.FAILED;
        }
        node.performAction(AccessibilityNodeInfo.ACTION_FOCUS);
        if (node.isClickable()) {
            node.performAction(AccessibilityNodeInfo.ACTION_CLICK);
        }
        Bundle args = new Bundle();
        args.putCharSequence(
                AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text);
        boolean done = node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args);
        if (!done || !readbackMatches(target, text)) {
            // Compose/WebView kadang menolak SET_TEXT atau mengaku
            // sukses tanpa mengubah teks; tempel lewat clipboard.
            AccessibilityNodeInfo fresh = liveAfterFill(target);
            if (fresh == null || !pasteFill(fresh, text)) {
                return done ? FillResult.READBACK_MISMATCH : FillResult.FAILED;
            }
            if (!readbackMatches(target, text)) {
                return FillResult.READBACK_MISMATCH;
            }
        }
        if (submit) {
            if (android.os.Build.VERSION.SDK_INT
                    < android.os.Build.VERSION_CODES.R) {
                return FillResult.SUBMIT_FAILED;
            }
            AccessibilityNodeInfo fresh = liveAfterFill(target);
            if (fresh == null || !fresh.performAction(
                    AccessibilityNodeInfo.AccessibilityAction
                            .ACTION_IME_ENTER.getId())) {
                return FillResult.SUBMIT_FAILED;
            }
        }
        return FillResult.OK;
    }

    public boolean scroll(ElementData target, String direction) {
        AccessibilityNodeInfo node = live(target);
        while (node != null) {
            if (node.isScrollable()) {
                int action = "up".equals(direction) || "left".equals(direction)
                        ? AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
                        : AccessibilityNodeInfo.ACTION_SCROLL_FORWARD;
                if (node.performAction(action)) {
                    return true;
                }
            }
            node = node.getParent();
        }
        Rect bounds = target.bounds;
        if (bounds.width() < 40 || bounds.height() < 40) {
            return false;
        }
        Path path = new Path();
        int centerX = bounds.centerX();
        int centerY = bounds.centerY();
        int dx = Math.max(40, bounds.width() / 3);
        int dy = Math.max(40, bounds.height() / 3);
        if ("up".equals(direction)) {
            path.moveTo(centerX, centerY - dy);
            path.lineTo(centerX, centerY + dy);
        } else if ("left".equals(direction)) {
            path.moveTo(centerX - dx, centerY);
            path.lineTo(centerX + dx, centerY);
        } else if ("right".equals(direction)) {
            path.moveTo(centerX + dx, centerY);
            path.lineTo(centerX - dx, centerY);
        } else {
            path.moveTo(centerX, centerY + dy);
            path.lineTo(centerX, centerY - dy);
        }
        return dispatchGesture(path, 280);
    }

    /**
     * Swipe umum: direction adalah arah gerakan jari. Tanpa target,
     * swipe layar penuh dari tepi yang aman; dengan target, di dalam
     * bounds elemen itu.
     */
    public boolean swipe(ElementData target, String direction) {
        Rect bounds;
        if (target != null) {
            bounds = target.bounds;
        } else {
            int width = service.getResources().getDisplayMetrics().widthPixels;
            int height = service.getResources().getDisplayMetrics().heightPixels;
            bounds = new Rect(0, 0, width, height);
        }
        if (bounds.width() < 40 || bounds.height() < 40) {
            return false;
        }
        int centerX = bounds.centerX();
        int centerY = bounds.centerY();
        int dx = Math.max(60, bounds.width() / 3);
        int dy = Math.max(60, bounds.height() / 3);
        Path path = new Path();
        switch (direction) {
            case "down":
                path.moveTo(centerX, Math.max(bounds.top + 20, centerY - dy));
                path.lineTo(centerX, Math.min(bounds.bottom - 20, centerY + dy));
                break;
            case "left":
                path.moveTo(Math.min(bounds.right - 20, centerX + dx), centerY);
                path.lineTo(Math.max(bounds.left + 20, centerX - dx), centerY);
                break;
            case "right":
                path.moveTo(Math.max(bounds.left + 20, centerX - dx), centerY);
                path.lineTo(Math.min(bounds.right - 20, centerX + dx), centerY);
                break;
            case "up":
            default:
                path.moveTo(centerX, Math.min(bounds.bottom - 20, centerY + dy));
                path.lineTo(centerX, Math.max(bounds.top + 20, centerY - dy));
                break;
        }
        return dispatchGesture(path, 320);
    }

    public boolean systemAction(String action) {
        int global;
        switch (action) {
            case "shade":
                global = AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS;
                break;
            case "quick_settings":
                global = AccessibilityService.GLOBAL_ACTION_QUICK_SETTINGS;
                break;
            case "recents":
                global = AccessibilityService.GLOBAL_ACTION_RECENTS;
                break;
            default:
                return false;
        }
        return service.performGlobalAction(global);
    }

    public boolean back() {
        return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_BACK);
    }

    public boolean home() {
        return service.performGlobalAction(AccessibilityService.GLOBAL_ACTION_HOME);
    }
}
