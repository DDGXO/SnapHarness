package com.dgxohq.snapharness;

import org.json.JSONObject;

import java.util.List;

/**
 * Tap terverifikasi: semantik dulu, gesture hanya bila terbukti
 * tidak berubah, dan snapshot aksi hanya dikembalikan sesudah
 * signature settle. Tanpa perubahan bermakna hasilnya
 * action_unverified, bukan ok.
 */
public final class TapVerifier {
    private final ActionRunner runner;
    private final ScreenState screen;
    private final ResponseFactory responses;
    private final WaitEngine waitEngine;
    private final RefRegistry registry;

    public TapVerifier(ActionRunner runner, ScreenState screen,
                       ResponseFactory responses, WaitEngine waitEngine,
                       RefRegistry registry) {
        this.runner = runner;
        this.screen = screen;
        this.responses = responses;
        this.waitEngine = waitEngine;
        this.registry = registry;
    }

    public JSONObject tapVerified(Object id, JSONObject request,
                                  ElementData target,
                                  List<ElementData> before) throws Exception {
        List<ElementData> latest = before;
        if (runner.semanticTap(target)) {
            for (int i = 0; i < 7; i++) {
                Thread.sleep(100);
                List<ElementData> elements = screen.freshOrEmpty();
                latest = elements;
                if (!elements.isEmpty()
                        && screen.meaningfulTapChange(target, before, elements)) {
                    return waitEngine.settleOrWait(id, request);
                }
            }
        }
        // Bounds bisa bergeser selama menunggu; gesture memakai
        // posisi elemen terbaru yang masih cocok dengan ref asal.
        ElementData gestureTarget = target;
        try {
            gestureTarget = registry.resolve(target.ref, latest);
        } catch (RefRegistry.StaleRef ignored) {
        }
        if (!runner.gestureTap(gestureTarget)) {
            List<ElementData> elements = screen.freshOrEmpty();
            return responses.error(id, "action_failed", "tap gagal",
                    elements, screen.capture(elements), request.optBoolean("redacted", false));
        }
        long deadline = System.currentTimeMillis() + 2500;
        List<ElementData> last = latest;
        while (true) {
            Thread.sleep(150);
            List<ElementData> elements = screen.freshOrEmpty();
            last = elements;
            if (!elements.isEmpty()
                    && screen.meaningfulTapChange(target, before, elements)) {
                return waitEngine.settleOrWait(id, request);
            }
            if (System.currentTimeMillis() >= deadline) {
                if (last.isEmpty()) {
                    return responses.error(id, "accessibility_unavailable",
                            "root aksesibilitas tidak tersedia atau kosong",
                            last, screen.capture(last), request.optBoolean("redacted", false));
                }
                return responses.error(id, "action_unverified",
                        "tap tidak terbukti mengubah layar",
                        last, screen.capture(last), request.optBoolean("redacted", false));
            }
        }
    }
}
