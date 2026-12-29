package com.dgxohq.snapharness;

import org.json.JSONObject;

import java.util.List;

/**
 * Penantian sesudah aksi: settle signature dan wait yang jujur.
 * Wait yang tidak tercapai sampai deadline adalah error timeout
 * dengan snapshot terakhir, bukan ok.
 */
public final class WaitEngine {
    private final ScreenState screen;
    private final ResponseFactory responses;

    public WaitEngine(ScreenState screen, ResponseFactory responses) {
        this.screen = screen;
        this.responses = responses;
    }

    public JSONObject afterAction(Object id, JSONObject request) throws Exception {
        JSONObject wait = request.optJSONObject("wait");
        if (wait != null) {
            long deadline = System.currentTimeMillis() + 5000;
            List<ElementData> last = screen.freshOrEmpty();
            while (true) {
                List<ElementData> elements = screen.freshOrEmpty();
                last = elements;
                if (!elements.isEmpty() && screen.conditionMet(elements, wait)) {
                    return responses.ok(id, elements, screen.capture(elements), request.optBoolean("redacted", false));
                }
                if (System.currentTimeMillis() >= deadline) {
                    if (last.isEmpty()) {
                        return responses.error(id, "accessibility_unavailable",
                                "root aksesibilitas tidak tersedia atau kosong",
                                last, screen.capture(last), request.optBoolean("redacted", false));
                    }
                    return responses.error(id, "timeout",
                            "kondisi wait tidak tercapai sebelum deadline",
                            last, screen.capture(last), request.optBoolean("redacted", false));
                }
                Thread.sleep(120);
            }
        }
        return settleOrWait(id, request);
    }

    /**
     * Poll sampai signature settle (dua polling identik; snapshot
     * transisi sangat kecil <=5 ref butuh tiga) dan wait tercapai.
     * Pemanggil tap sudah membuktikan perubahan bermakna, jadi
     * settle yang tidak kunjung diam mengembalikan snapshot terakhir.
     */
    public JSONObject settleOrWait(Object id, JSONObject request) throws Exception {
        JSONObject wait = request.optJSONObject("wait");
        long deadline = System.currentTimeMillis() + (wait != null ? 5000 : 2500);
        List<ElementData> last = screen.freshOrEmpty();
        String previous = null;
        int identical = 0;
        while (true) {
            List<ElementData> elements = screen.freshOrEmpty();
            last = elements;
            String signature = screen.signatureOf(elements);
            identical = signature.equals(previous) ? identical + 1 : 1;
            previous = signature;
            int needed = elements.size() <= 5 ? 3 : 2;
            boolean settled = identical >= needed;
            boolean waitMet = wait == null || screen.conditionMet(elements, wait);
            if (settled && waitMet && !elements.isEmpty()) {
                return responses.ok(id, elements, screen.capture(elements), request.optBoolean("redacted", false));
            }
            if (System.currentTimeMillis() >= deadline) {
                if (wait != null && !waitMet) {
                    return responses.error(id, "timeout",
                            "kondisi wait tidak tercapai sebelum deadline",
                            last, screen.capture(last), request.optBoolean("redacted", false));
                }
                if (last.isEmpty()) {
                    return responses.error(id, "accessibility_unavailable",
                            "root aksesibilitas tidak tersedia atau kosong",
                            last, screen.capture(last), request.optBoolean("redacted", false));
                }
                return responses.ok(id, last, screen.capture(last), request.optBoolean("redacted", false));
            }
            Thread.sleep(120);
        }
    }
}
