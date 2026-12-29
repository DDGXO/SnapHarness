package com.dgxohq.snapharness;

import org.json.JSONObject;

import java.util.List;

/** Bentuk respons protokol; semua respons membawa session daemon. */
public final class ResponseFactory {
    private final String session;
    private final RefRegistry registry;
    private final ScreenState screen;

    public ResponseFactory(String session, RefRegistry registry,
                           ScreenState screen) {
        this.session = session;
        this.registry = registry;
        this.screen = screen;
    }

    public String session() {
        return session;
    }

    public JSONObject ok(Object id, List<ElementData> elements, int generation)
            throws Exception {
        return ok(id, elements, generation, false);
    }

    public JSONObject ok(Object id, List<ElementData> elements, int generation,
                         boolean redacted) throws Exception {
        String pkg = screen.packageOf(elements);
        return new JSONObject()
                .put("id", id == null ? JSONObject.NULL : id)
                .put("ok", true)
                .put("gen", generation)
                .put("session", session)
                .put("state", screen.deviceState().toJson(pkg))
                .put("snapshot", TreeMapper.render(
                        pkg, generation, session, elements,
                        screen.deviceState().headerSuffix(), redacted));
    }

    /** Respons perintah background: data tanpa snapshot layar. */
    public JSONObject data(Object id, JSONObject payload)
            throws Exception {
        return new JSONObject()
                .put("id", id == null ? JSONObject.NULL : id)
                .put("ok", true)
                .put("gen", registry.generation())
                .put("session", session)
                .put("snapshot", "")
                .put("data", payload);
    }

    public JSONObject health(Object id, int port, boolean bound,
                             boolean rootAvailable, String activePackage)
            throws Exception {
        return new JSONObject()
                .put("id", id == null ? JSONObject.NULL : id)
                .put("ok", true)
                .put("gen", registry.generation())
                .put("session", session)
                .put("snapshot", "")
                .put("port", port)
                .put("bound", bound)
                .put("root_available", rootAvailable)
                .put("package", activePackage)
                .put("state", screen.deviceState().toJson(activePackage));
    }

    public JSONObject error(Object id, String code, String message) {
        try {
            return new JSONObject()
                    .put("id", id == null ? JSONObject.NULL : id)
                    .put("ok", false)
                    .put("error", code)
                    .put("message", message)
                    .put("gen", registry.generation())
                    .put("session", session)
                    .put("snapshot", "");
        } catch (Exception ignored) {
            return new JSONObject();
        }
    }

    public JSONObject error(Object id, String code, String message,
                            List<ElementData> elements, int generation) {
        return error(id, code, message, elements, generation, false);
    }

    public JSONObject error(Object id, String code, String message,
                            List<ElementData> elements, int generation,
                            boolean redacted) {
        try {
            String pkg = screen.packageOf(elements);
            return new JSONObject()
                    .put("id", id == null ? JSONObject.NULL : id)
                    .put("ok", false)
                    .put("error", code)
                    .put("message", message)
                    .put("gen", generation)
                    .put("session", session)
                    .put("state", screen.deviceState().toJson(pkg))
                    .put("snapshot", TreeMapper.render(
                            pkg, generation, session, elements,
                            screen.deviceState().headerSuffix(), redacted));
        } catch (Exception ignored) {
            return error(id, code, message);
        }
    }

    public JSONObject stale(Object id, RefRegistry.StaleRef stale) {
        return stale(id, stale, false);
    }

    public JSONObject stale(Object id, RefRegistry.StaleRef stale,
                            boolean redacted) {
        return error(id, "stale_ref", stale.reason,
                stale.fresh, stale.freshGeneration, redacted);
    }
}
