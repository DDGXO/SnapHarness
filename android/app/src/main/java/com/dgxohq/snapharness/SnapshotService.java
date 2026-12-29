package com.dgxohq.snapharness;

import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.AccessibilityEvent;

/** AccessibilityService: sumber tree semantik dan rumah daemon. */
public final class SnapshotService extends AccessibilityService {
    private DaemonServer server;
    private volatile long eventCount;

    @Override
    protected void onServiceConnected() {
        super.onServiceConnected();
        if (server == null) {
            server = new DaemonServer(this);
        }
        server.start();
    }

    @Override
    public void onAccessibilityEvent(AccessibilityEvent event) {
        eventCount++;
    }

    @Override
    public void onInterrupt() {
    }

    @Override
    public void onDestroy() {
        if (server != null) {
            server.stop();
            server = null;
        }
        super.onDestroy();
    }

    @Override
    public boolean onUnbind(android.content.Intent intent) {
        if (server != null) {
            server.stop();
            server = null;
        }
        return super.onUnbind(intent);
    }

    public long eventCount() {
        return eventCount;
    }
}
