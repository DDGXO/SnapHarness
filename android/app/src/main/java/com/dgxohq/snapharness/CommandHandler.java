package com.dgxohq.snapharness;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Dispatch perintah protokol ke runner, makro, dan launcher. */
public final class CommandHandler {
    private final ScreenState screen;
    private final ActionRunner runner;
    private final ResponseFactory responses;
    private final WaitEngine waitEngine;
    private final TapVerifier tapVerifier;
    private final AppLauncher launcher;
    private final RefRegistry registry;
    private final BackgroundRouter background;

    public CommandHandler(ScreenState screen, ActionRunner runner,
                          ResponseFactory responses, WaitEngine waitEngine,
                          TapVerifier tapVerifier, AppLauncher launcher,
                          RefRegistry registry,
                          BackgroundRouter background) {
        this.screen = screen;
        this.runner = runner;
        this.responses = responses;
        this.waitEngine = waitEngine;
        this.tapVerifier = tapVerifier;
        this.launcher = launcher;
        this.registry = registry;
        this.background = background;
    }

    private JSONObject accessibilityError(Object id, List<ElementData> elements) {
        return accessibilityError(id, elements, false);
    }

    private JSONObject accessibilityError(Object id, List<ElementData> elements,
                                          boolean redacted) {
        return responses.error(id, "accessibility_unavailable",
                "root aksesibilitas tidak tersedia atau kosong",
                elements, screen.capture(elements), redacted);
    }

    private boolean redacted(JSONObject request) {
        return request.optBoolean("redacted", false);
    }

    /** Gerbang aksi berdampak; null berarti boleh jalan. */
    private JSONObject gate(Object id, JSONObject request, ElementData target,
                            List<ElementData> before) throws Exception {
        String action = ConfirmationGate.detectedAction(target);
        if (action.isEmpty() && "fill".equals(request.optString("cmd"))
                && request.optBoolean("submit", false)
                && "message-input".equals(target.alias)) {
            action = "send";
        }
        if (!action.isEmpty() && !ConfirmationGate.confirmed(request, action)) {
            return responses.error(id, "confirmation_required",
                    "aksi " + action + " butuh confirm=\"" + action + "\"",
                    before, screen.capture(before), redacted(request))
                    .put("action", action);
        }
        return null;
    }

    /**
     * Verifikasi perubahan signature+state sesudah aksi sistem/scroll/
     * longpress/back/home. Tanpa perubahan: action_unverified jujur.
     */
    private JSONObject verifyChange(Object id, JSONObject request,
                                    List<ElementData> before) throws Exception {
        return verifyChange(id, request, before, "");
    }

    private JSONObject verifyChange(Object id, JSONObject request,
                                    List<ElementData> before, String action)
            throws Exception {
        if (request.optJSONObject("wait") != null) {
            return waitEngine.afterAction(id, request);
        }
        String beforeSignature = screen.signatureOf(before);
        long deadline = System.currentTimeMillis() + 2500;
        List<ElementData> last = before;
        String previous = null;
        int identical = 0;
        boolean changed = false;
        while (true) {
            Thread.sleep(120);
            List<ElementData> elements = screen.freshOrEmpty();
            last = elements;
            String signature = screen.signatureOf(elements);
            identical = signature.equals(previous) ? identical + 1 : 1;
            previous = signature;
            changed = changed || !signature.equals(beforeSignature);
            int needed = elements.size() <= 5 ? 3 : 2;
            if (changed && identical >= needed && !elements.isEmpty()) {
                return responses.ok(id, elements, screen.capture(elements),
                        redacted(request));
            }
            if (System.currentTimeMillis() >= deadline) {
                if (!changed) {
                    // Home idempoten: sudah di launcher = tujuan tercapai.
                    if ("home".equals(action)
                            && screen.packageOf(last).contains("launcher")) {
                        return responses.ok(id, last,
                                screen.capture(last), redacted(request));
                    }
                    return responses.error(id, "action_unverified",
                            "aksi tidak terbukti mengubah layar/state",
                            last, screen.capture(last), redacted(request));
                }
                return responses.ok(id, last, screen.capture(last),
                        redacted(request));
            }
        }
    }

    /** Snapshot segar yang wajib tidak kosong untuk memulai perintah. */
    private List<ElementData> freshStrict(Object id, JSONObject[] errorOut)
            throws ScreenState.AccessibilityUnavailable {
        List<ElementData> elements = screen.freshElements();
        if (elements.isEmpty()) {
            errorOut[0] = accessibilityError(id, elements);
            return null;
        }
        return elements;
    }

    public JSONObject handle(JSONObject request) {
        Object id = request.opt("id");
        String validationError = ProtocolValidator.validate(request);
        if (validationError != null) {
            return responses.error(id, "protocol_error", validationError);
        }
        if (request.has("session")
                && !responses.session().equals(request.optString("session"))) {
            List<ElementData> fresh = screen.freshOrEmpty();
            return responses.error(id, "stale_ref",
                    "session tidak cocok, daemon sudah restart",
                    fresh, screen.capture(fresh), redacted(request));
        }
        String cmd = request.optString("cmd", "");
        try {
            // Jalur background dulu: adapter API atau intent
            // lewati-UI, tanpa menyentuh layar pengguna.
            if (BackgroundRouter.isBackground(cmd)) {
                return background.handle(id, request);
            }
            switch (cmd) {
                case "snapshot": {
                    JSONObject[] error = new JSONObject[1];
                    List<ElementData> elements = freshStrict(id, error);
                    if (elements == null) {
                        return error[0];
                    }
                    return responses.ok(id, elements, screen.capture(elements), redacted(request));
                }
                case "tap": {
                    JSONObject[] error = new JSONObject[1];
                    List<ElementData> before = freshStrict(id, error);
                    if (before == null) {
                        return error[0];
                    }
                    ElementData target = registry.resolve(
                            request.getString("ref"), before);
                    JSONObject gated = gate(id, request, target, before);
                    if (gated != null) {
                        return gated;
                    }
                    return tapVerifier.tapVerified(id, request, target, before);
                }
                case "longpress":
                case "fill":
                case "scroll":
                    return refCommand(id, request, cmd);
                case "find_and_tap":
                    return findAndTap(id, request);
                case "find":
                    return find(id, request);
                case "swipe":
                    return swipe(id, request);
                case "shade":
                case "recents":
                case "quick_settings": {
                    JSONObject[] error = new JSONObject[1];
                    List<ElementData> before = freshStrict(id, error);
                    if (before == null) {
                        return error[0];
                    }
                    if (!runner.systemAction(cmd)) {
                        List<ElementData> elements = screen.freshOrEmpty();
                        return responses.error(id, "action_failed",
                                cmd + " gagal", elements,
                                screen.capture(elements), redacted(request));
                    }
                    return verifyChange(id, request, before, cmd);
                }
                case "orientation": {
                    JSONObject[] error = new JSONObject[1];
                    List<ElementData> elements = freshStrict(id, error);
                    if (elements == null) {
                        return error[0];
                    }
                    return responses.ok(id, elements,
                            screen.capture(elements), redacted(request));
                }
                case "open_url":
                    return launcher.openUrl(
                            id, request, request.getString("url"));
                case "scroll_until":
                    return scrollUntil(id, request);
                case "open_app": {
                    String pkg = launcher.packageFor(request.getString("target"));
                    if (!launcher.openApp(pkg)) {
                        List<ElementData> elements = screen.freshOrEmpty();
                        return responses.error(id, "not_found",
                                "aplikasi tidak ditemukan",
                                elements, screen.capture(elements),
                                redacted(request));
                    }
                    return launcher.afterOpenApp(id, request, pkg);
                }
                case "open_search":
                    return launcher.openSearch(
                            id, request, request.getString("text"));
                case "back":
                case "home": {
                    JSONObject[] error = new JSONObject[1];
                    List<ElementData> before = freshStrict(id, error);
                    if (before == null) {
                        return error[0];
                    }
                    boolean done = cmd.equals("back")
                            ? runner.back() : runner.home();
                    if (!done) {
                        List<ElementData> elements = screen.freshOrEmpty();
                        return responses.error(id, "action_failed",
                                cmd + " gagal", elements,
                                screen.capture(elements), redacted(request));
                    }
                    return verifyChange(id, request, before, cmd);
                }
                case "wait_for":
                    return waitEngine.afterAction(id, request);
                default:
                    return responses.error(id, "protocol_error",
                            "cmd tidak dikenal: " + cmd);
            }
        } catch (RefRegistry.StaleRef stale) {
            return responses.stale(id, stale, redacted(request));
        } catch (ScreenState.AccessibilityUnavailable unavailable) {
            return accessibilityError(id, screen.freshOrEmpty(), redacted(request));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            return responses.error(id, "internal_error", "perintah terinterupsi");
        } catch (Exception error) {
            List<ElementData> elements = screen.freshOrEmpty();
            return responses.error(id, "internal_error",
                    String.valueOf(error.getMessage()),
                    elements, screen.capture(elements), redacted(request));
        }
    }

    private JSONObject refCommand(Object id, JSONObject request, String cmd)
            throws Exception {
        JSONObject[] error = new JSONObject[1];
        List<ElementData> before = freshStrict(id, error);
        if (before == null) {
            return error[0];
        }
        ElementData target = registry.resolve(request.getString("ref"), before);
        JSONObject gated = gate(id, request, target, before);
        if (gated != null) {
            return gated;
        }
        if (cmd.equals("fill")) {
            String text = request.getString("text");
            boolean submit = request.optBoolean("submit", false);
            ActionRunner.FillResult result = runner.fill(target, text, submit);
            if (result != ActionRunner.FillResult.OK) {
                // Play Store: submit UI kembali ke beranda pada perangkat
                // ini; jalur resmi adalah intent open_search terverifikasi.
                if (submit && "com.android.vending".equals(target.packageName)) {
                    return launcher.openSearch(id, request, text);
                }
                // Browser: teks masuk, saran persis muncul, readback
                // address bar tidak sama. Tap saran persis lalu buktikan.
                if (submit && runner.tapSuggestion(text)) {
                    return waitEngine.afterAction(id, request);
                }
                List<ElementData> elements = screen.freshOrEmpty();
                boolean textSeen = false;
                for (ElementData element : elements) {
                    if (ElementQuery.textScore(element, text, false) >= 80) {
                        textSeen = true;
                        break;
                    }
                }
                if (textSeen && !submit) {
                    return waitEngine.afterAction(id, request);
                }
                String code = result == ActionRunner.FillResult.SUBMIT_FAILED
                        ? "submit_failed"
                        : result == ActionRunner.FillResult.READBACK_MISMATCH
                                ? "fill_unverified" : "action_failed";
                return responses.error(id, code, "fill gagal: " + result,
                        elements, screen.capture(elements), redacted(request));
            }
            if (submit && "com.android.vending".equals(target.packageName)) {
                // Submit mengaku ok tetapi bisa kembali beranda; buktikan
                // konteks hasil, selain itu pakai intent resmi.
                Thread.sleep(600);
                List<ElementData> elements = screen.freshOrEmpty();
                if (!screen.playSearchArrived(elements, text)) {
                    return launcher.openSearch(id, request, text);
                }
            }
            return waitEngine.afterAction(id, request);
        }
        boolean done = cmd.equals("longpress")
                ? runner.longpress(target)
                : runner.scroll(target, request.optString("direction", "down"));
        if (!done) {
            List<ElementData> elements = screen.freshOrEmpty();
            return responses.error(id, "action_failed", cmd + " gagal",
                    elements, screen.capture(elements), redacted(request));
        }
        return verifyChange(id, request, before);
    }

    private JSONObject find(Object id, JSONObject request) throws Exception {
        JSONObject[] error = new JSONObject[1];
        List<ElementData> elements = freshStrict(id, error);
        if (elements == null) {
            return error[0];
        }
        List<ElementQuery.Match> matches = ElementQuery.query(elements, request);
        int generation = screen.capture(elements);
        if (matches.isEmpty()) {
            return responses.error(id, "not_found", "elemen tidak ditemukan",
                    elements, generation, redacted(request));
        }
        JSONArray array = new JSONArray();
        for (int i = 0; i < Math.min(20, matches.size()); i++) {
            ElementQuery.Match match = matches.get(i);
            array.put(new JSONObject()
                    .put("ref", match.element.ref)
                    .put("internal_ref", "@" + match.element.internalId)
                    .put("role", match.element.role)
                    .put("score", match.score));
        }
        return responses.ok(id, elements, generation, redacted(request))
                .put("matches", array);
    }

    private JSONObject swipe(Object id, JSONObject request) throws Exception {
        JSONObject[] error = new JSONObject[1];
        List<ElementData> before = freshStrict(id, error);
        if (before == null) {
            return error[0];
        }
        ElementData target = null;
        if (request.has("ref")) {
            target = registry.resolve(request.getString("ref"), before);
            before = screen.freshOrEmpty();
        }
        if (!runner.swipe(target, request.optString("direction", "up"))) {
            List<ElementData> elements = screen.freshOrEmpty();
            return responses.error(id, "action_failed", "swipe gagal",
                    elements, screen.capture(elements), redacted(request));
        }
        return verifyChange(id, request, before);
    }

    private JSONObject findAndTap(Object id, JSONObject request) throws Exception {
        String text = request.getString("text");
        JSONObject[] error = new JSONObject[1];
        List<ElementData> elements = freshStrict(id, error);
        if (elements == null) {
            return error[0];
        }
        int generation = screen.capture(elements);
        JSONObject criteria = new JSONObject(request.toString());
        criteria.put("clickable", true);
        List<ElementQuery.Match> matches = ElementQuery.query(elements, criteria);
        if (matches.isEmpty()) {
            return responses.error(id, "not_found",
                    "teks tidak ditemukan: " + text, elements, generation,
                    redacted(request));
        }
        ElementData target = ElementQuery.bestUnique(matches);
        if (target == null) {
            StringBuilder refs = new StringBuilder();
            for (ElementQuery.Match match : matches) {
                if (refs.length() > 0) {
                    refs.append(", ");
                }
                refs.append(match.element.ref);
            }
            return responses.error(id, "ambiguous",
                    "teks ambigu: " + text + " cocok " + refs,
                    elements, generation, redacted(request));
        }
        JSONObject gated = gate(id, request, target, elements);
        if (gated != null) {
            return gated;
        }
        return tapVerifier.tapVerified(id, request, target, elements);
    }

    private JSONObject scrollUntil(Object id, JSONObject request) throws Exception {
        String text = request.getString("text");
        String direction = request.optString("direction", "down");
        List<ElementData> last = screen.freshOrEmpty();
        String previousSignature = "";
        int unchanged = 0;
        for (int i = 0; i <= 20; i++) {
            List<ElementData> elements = screen.freshOrEmpty();
            last = elements;
            if (!ElementQuery.query(elements, request).isEmpty()) {
                if (request.optJSONObject("wait") != null) {
                    return waitEngine.afterAction(id, request);
                }
                return responses.ok(id, elements, screen.capture(elements),
                        redacted(request));
            }
            String signature = screen.signatureOf(elements);
            unchanged = signature.equals(previousSignature) ? unchanged + 1 : 0;
            previousSignature = signature;
            if (unchanged >= 2) {
                break;
            }
            ElementData scrollable = null;
            for (ElementData element : elements) {
                if (element.scrollable) {
                    scrollable = element;
                    break;
                }
            }
            if (scrollable == null) {
                // Permukaan tanpa node scrollable: swipe layar umum.
                if (!runner.swipe(null,
                        direction.equals("down") ? "up"
                                : direction.equals("up") ? "down" : direction)) {
                    break;
                }
            } else if (!runner.scroll(scrollable, direction)) {
                if (!runner.swipe(scrollable,
                        direction.equals("down") ? "up"
                                : direction.equals("up") ? "down" : direction)) {
                    return responses.error(id, "action_failed", "scroll gagal",
                            last, screen.capture(last), redacted(request));
                }
            }
            Thread.sleep(250);
        }
        if (last.isEmpty()) {
            return accessibilityError(id, last, redacted(request));
        }
        return responses.error(id, "not_found",
                "target tidak muncul: " + text, last, screen.capture(last),
                redacted(request));
    }
}
