package com.dgxohq.snapharness;

import android.app.KeyguardManager;
import android.content.Context;
import android.content.res.Configuration;
import android.os.PowerManager;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityWindowInfo;

import org.json.JSONObject;

import java.util.List;

/** State perangkat yang bisa dibuktikan untuk header snapshot. */
public final class DeviceState {
    private final SnapshotService service;

    public DeviceState(SnapshotService service) {
        this.service = service;
    }

    public String keyboardState() {
        try {
            List<AccessibilityWindowInfo> windows = service.getWindows();
            if (windows == null) {
                return "unknown";
            }
            for (AccessibilityWindowInfo window : windows) {
                if (window.getType()
                        == AccessibilityWindowInfo.TYPE_INPUT_METHOD) {
                    return "visible";
                }
            }
            return "hidden";
        } catch (Exception ignored) {
            return "unknown";
        }
    }

    public String orientationState() {
        // Metrik jendela nyata: konfigurasi service tidak mengikuti
        // rotasi display/aplikasi (live Settings tetap portrait).
        try {
            WindowManager wm = (WindowManager) service
                    .getSystemService(Context.WINDOW_SERVICE);
            if (wm != null) {
                android.graphics.Rect bounds =
                        wm.getCurrentWindowMetrics().getBounds();
                if (bounds.width() > bounds.height()) return "landscape";
                if (bounds.height() > bounds.width()) return "portrait";
            }
        } catch (Exception ignored) {
        }
        int orientation = service.getResources().getConfiguration().orientation;
        if (orientation == Configuration.ORIENTATION_PORTRAIT) {
            return "portrait";
        }
        if (orientation == Configuration.ORIENTATION_LANDSCAPE) {
            return "landscape";
        }
        return "unknown";
    }

    public String screenState() {
        try {
            PowerManager power = (PowerManager) service
                    .getSystemService(Context.POWER_SERVICE);
            if (power == null) {
                return "unknown";
            }
            return power.isInteractive() ? "on" : "off";
        } catch (Exception ignored) {
            return "unknown";
        }
    }

    public String lockState() {
        try {
            KeyguardManager keyguard = (KeyguardManager) service
                    .getSystemService(Context.KEYGUARD_SERVICE);
            if (keyguard == null) {
                return "unknown";
            }
            return keyguard.isKeyguardLocked() ? "locked" : "unlocked";
        } catch (Exception ignored) {
            return "unknown";
        }
    }

    public String windowState() {
        try {
            List<AccessibilityWindowInfo> windows = service.getWindows();
            if (windows == null || windows.isEmpty()) {
                return "unknown";
            }
            for (AccessibilityWindowInfo window : windows) {
                if (window.isActive() || window.isFocused()) {
                    return TreeMapper.windowTypeName(window.getType());
                }
            }
            return TreeMapper.windowTypeName(windows.get(0).getType());
        } catch (Exception ignored) {
            return "unknown";
        }
    }

    public JSONObject toJson(String packageName) throws Exception {
        return new JSONObject()
                .put("package", packageName)
                .put("window", windowState())
                .put("keyboard", keyboardState())
                .put("orientation", orientationState())
                .put("screen", screenState())
                .put("lock", lockState());
    }

    public String headerSuffix() {
        return " window=" + windowState()
                + " keyboard=" + keyboardState()
                + " orientation=" + orientationState()
                + " screen=" + screenState()
                + " lock=" + lockState();
    }

    public String signature() {
        return windowState() + "|" + keyboardState() + "|"
                + orientationState() + "|" + screenState() + "|" + lockState();
    }
}
