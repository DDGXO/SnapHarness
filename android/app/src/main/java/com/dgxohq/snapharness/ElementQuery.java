package com.dgxohq.snapharness;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;

/** Pencarian elemen universal tanpa bergantung alias khusus aplikasi. */
public final class ElementQuery {
    private ElementQuery() {
    }

    public static final class Match {
        public final int score;
        public final ElementData element;

        Match(int score, ElementData element) {
            this.score = score;
            this.element = element;
        }
    }

    private static String leaf(ElementData element) {
        String resource = element.resourceId == null ? "" : element.resourceId;
        int slash = resource.lastIndexOf('/');
        return ElementData.lower(slash >= 0 ? resource.substring(slash + 1) : resource);
    }

    private static List<String> segments(ElementData element) {
        List<String> values = new ArrayList<>();
        values.add(ElementData.lower(element.label()));
        values.add(ElementData.lower(element.hint));
        if (element.subtitle != null) {
            for (String part : element.subtitle.split("\\n| · ")) {
                values.add(ElementData.lower(part));
            }
        }
        if (element.parentPath != null) {
            for (String part : element.parentPath.split("/")) {
                values.add(ElementData.lower(part));
            }
        }
        values.removeIf(String::isEmpty);
        return values;
    }

    public static int textScore(ElementData element, String text, boolean exact) {
        String wanted = ElementData.lower(text);
        if (wanted.isEmpty()) {
            return 0;
        }
        List<String> segments = segments(element);
        if (segments.contains(wanted)) {
            return 100;
        }
        if (exact) {
            return 0;
        }
        String leaf = leaf(element);
        if (wanted.equals(leaf) || wanted.equals(leaf.replace('_', ' '))) {
            return 95;
        }
        for (String segment : segments) {
            if (segment.contains(wanted)) {
                return 80;
            }
        }
        String combined = String.join(" ", segments) + " " + leaf.replace('_', ' ');
        boolean allTokens = true;
        boolean anyToken = false;
        for (String token : wanted.split("[^a-z0-9]+")) {
            if (token.isEmpty()) {
                continue;
            }
            anyToken = true;
            if (!combined.contains(token)) {
                allTokens = false;
            }
        }
        return anyToken && allTokens ? 60 : 0;
    }

    public static boolean matchesText(ElementData element, String text) {
        return textScore(element, text, false) > 0;
    }

    private static boolean hasAction(ElementData element, String action) {
        switch (action) {
            case "tap":
            case "click":
                return element.clickable;
            case "longpress":
                return element.longClickable;
            case "fill":
                return element.editable;
            case "scroll":
            case "swipe":
                return element.scrollable;
            default:
                return false;
        }
    }

    public static List<Match> query(List<ElementData> elements, JSONObject criteria) {
        String text = criteria.optString("text", "");
        boolean exact = criteria.optBoolean("exact", false);
        String role = ElementData.lower(criteria.optString("role", ""));
        String resource = ElementData.lower(criteria.optString("resource", ""));
        String action = ElementData.lower(criteria.optString("action", ""));
        String pkg = ElementData.lower(criteria.optString("package", ""));
        List<Match> found = new ArrayList<>();
        for (ElementData element : elements) {
            if (!role.isEmpty() && !role.equals(ElementData.lower(element.role))) {
                continue;
            }
            if (!pkg.isEmpty() && !pkg.equals(ElementData.lower(element.packageName))) {
                continue;
            }
            if (!resource.isEmpty()) {
                String leaf = leaf(element);
                if (!resource.equals(leaf)
                        && !resource.equals(ElementData.lower(element.resourceId))
                        && !leaf.contains(resource)) {
                    continue;
                }
            }
            if (!action.isEmpty() && !hasAction(element, action)) {
                continue;
            }
            if (criteria.has("clickable")
                    && element.clickable != criteria.optBoolean("clickable")) {
                continue;
            }
            int score = text.isEmpty() ? 50 : textScore(element, text, exact);
            if (score > 0) {
                if (element.clickable || element.editable || element.scrollable) {
                    score += 5;
                }
                found.add(new Match(score, element));
            }
        }
        found.sort((a, b) -> {
            int byScore = Integer.compare(b.score, a.score);
            return byScore != 0 ? byScore : a.element.ref.compareTo(b.element.ref);
        });
        return found;
    }

    public static ElementData bestUnique(List<Match> matches) {
        if (matches.isEmpty()) {
            return null;
        }
        if (matches.size() > 1 && matches.get(0).score == matches.get(1).score) {
            return null;
        }
        return matches.get(0).element;
    }
}
