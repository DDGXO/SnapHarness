package com.dgxohq.snapharness;

import java.text.Normalizer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Alias semantik; cermin sh_core/alias.py.
 *
 * Alias Play Store bergantung konteks layar: baris aplikasi yang sama
 * adalah @app-<slug> di beranda/rekomendasi, @suggestion-<slug> di
 * saran pencarian, dan @result-<slug> hanya bila konteks hasil
 * pencarian terdeteksi. Header query hasil adalah @search-query dan
 * tab bawah Telusuri adalah @tab-search bila ada header/field
 * pencarian lain.
 */
public final class AliasRules {
    private AliasRules() {
    }

    private static final String PLAY_PACKAGE = "com.android.vending";
    private static final String[] PLAY_PHRASES = {
            "telusuri google play", "search google play"};
    private static final String[] RELATED_PHRASES = {
            "terkait penelusuran", "related to your search"};

    static String slug(String value) {
        String ascii = Normalizer.normalize(value == null ? "" : value,
                Normalizer.Form.NFKD).replaceAll("[^\\p{ASCII}]", "");
        String slug = ascii.toLowerCase().replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-+|-+$", "");
        if (slug.length() > 40) {
            slug = slug.substring(0, 40).replaceAll("-+$", "");
        }
        return slug.isEmpty() ? "item" : slug;
    }

    private static String leaf(String resourceId) {
        if (resourceId == null) {
            return "";
        }
        int slash = resourceId.lastIndexOf('/');
        return ElementData.lower(slash >= 0 ? resourceId.substring(slash + 1) : resourceId);
    }

    private static String titleOf(ElementData element) {
        String title = element.label().trim();
        if (title.isEmpty() && element.subtitle != null) {
            title = element.subtitle.split("\\n| · ", 2)[0].trim();
        }
        return title;
    }

    private static boolean isPlay(ElementData element) {
        return PLAY_PACKAGE.equals(element.packageName);
    }

    private static boolean containsAny(String text, String[] phrases) {
        for (String phrase : phrases) {
            if (text.contains(phrase)) {
                return true;
            }
        }
        return false;
    }

    private static boolean isExactPhrase(String text, String[] phrases) {
        for (String phrase : phrases) {
            if (text.equals(phrase)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Penanda konteks hasil pencarian. Label persis "Telusuri Google
     * Play" adalah search bar beranda, bukan header hasil; frasa itu
     * baru penanda hasil di subtitle header atau label header yang
     * juga memuat query.
     */
    private static boolean resultsMarker(ElementData element) {
        if (!isPlay(element)) {
            return false;
        }
        String label = ElementData.lower(element.label());
        String subtitle = ElementData.lower(element.subtitle);
        if (containsAny(label, RELATED_PHRASES)
                || containsAny(subtitle, RELATED_PHRASES)) {
            return true;
        }
        if (containsAny(subtitle, PLAY_PHRASES)) {
            return true;
        }
        if (containsAny(label, PLAY_PHRASES)
                && !isExactPhrase(label, PLAY_PHRASES)) {
            return true;
        }
        // Header hasil PUBG live: label query polos pada resource
        // search di area atas, tanpa frasa Play/terkait terlihat.
        return !element.editable && searchLeaf(leaf(element.resourceId))
                && !label.isEmpty()
                && !label.equals("cari") && !label.equals("search")
                && !label.equals("telusuri") && !label.equals("find")
                && !isExactPhrase(label, PLAY_PHRASES)
                && element.bounds.top < 400;
    }

    public static boolean playResultsContext(List<ElementData> elements) {
        for (ElementData element : elements) {
            if (resultsMarker(element)) {
                return true;
            }
        }
        return false;
    }

    private static boolean searchLeaf(String leaf) {
        return leaf.equals("search")
                || leaf.equals("search_bar")
                || leaf.equals("search_box")
                || leaf.equals("search_button")
                || leaf.equals("search_container")
                || leaf.equals("search_field")
                || leaf.equals("search_input")
                || leaf.equals("search_src_text");
    }

    /**
     * Bukti elemen editable memang field pencarian. Editable Play
     * Store tidak otomatis search tanpa bukti label/resource/hint.
     */
    private static boolean searchEvidence(ElementData element) {
        String leaf = leaf(element.resourceId);
        if (searchLeaf(leaf) || leaf.contains("search")) {
            return true;
        }
        String[] texts = {
                ElementData.lower(element.label()),
                ElementData.lower(element.hint),
                ElementData.lower(element.subtitle)};
        for (String text : texts) {
            if (containsAny(text, PLAY_PHRASES)
                    || text.contains("cari aplikasi")
                    || text.contains("search apps")
                    || text.contains("atau cari")
                    || text.contains("or search")) {
                return true;
            }
            for (String word : text.split("[^a-z0-9]+")) {
                if (word.equals("cari") || word.equals("search")
                        || word.equals("telusuri") || word.equals("find")) {
                    return true;
                }
            }
        }
        return false;
    }

    private static boolean isSearchField(ElementData element) {
        return element.editable && searchEvidence(element);
    }

    private static boolean isHeaderQuery(ElementData element, boolean results) {
        if (!isPlay(element) || element.editable) {
            return false;
        }
        String label = ElementData.lower(element.label());
        String subtitle = ElementData.lower(element.subtitle);
        if (containsAny(subtitle, PLAY_PHRASES)) {
            return true;
        }
        if (containsAny(label, PLAY_PHRASES)
                && !isExactPhrase(label, PLAY_PHRASES)) {
            return true;
        }
        return (results || element.bounds.top < 400)
                && searchLeaf(leaf(element.resourceId))
                && !label.isEmpty()
                && !label.equals("cari") && !label.equals("search")
                && !label.equals("telusuri") && !label.equals("find")
                && !isExactPhrase(label, PLAY_PHRASES);
    }

    private static boolean isTabCandidate(ElementData element, int maxBottom) {
        if (!isPlay(element) || element.editable) {
            return false;
        }
        String title = ElementData.lower(titleOf(element));
        if (!title.equals("telusuri") && !title.equals("search")) {
            return false;
        }
        if (leaf(element.resourceId).contains("tab")
                || "tab".equals(element.role)) {
            return true;
        }
        return maxBottom > 0 && element.bounds.top >= 0.7 * maxBottom;
    }

    private static boolean isOtherSearch(ElementData element, boolean results,
                                         int maxBottom) {
        if (isTabCandidate(element, maxBottom)) {
            return false;
        }
        if (isSearchField(element) || isHeaderQuery(element, results)) {
            return true;
        }
        if (element.editable) {
            return false;
        }
        String label = ElementData.lower(element.label());
        String subtitle = ElementData.lower(element.subtitle);
        String leaf = leaf(element.resourceId);
        return label.equals("cari") || label.equals("search")
                || label.equals("telusuri") || label.equals("find")
                || isExactPhrase(label, PLAY_PHRASES)
                || label.contains("atau cari") || label.contains("or search")
                || subtitle.contains("cari aplikasi")
                || subtitle.contains("search apps")
                || (searchLeaf(leaf) && !leaf.contains("filter")
                        && !leaf.contains("chip"));
    }

    private static final class Context {
        boolean results;
        boolean suggestions;
        boolean hasSearchOther;
        int maxBottom;
    }

    private static Context contextFor(List<ElementData> elements) {
        Context context = new Context();
        for (ElementData element : elements) {
            context.maxBottom = Math.max(context.maxBottom, element.bounds.bottom);
        }
        context.results = playResultsContext(elements);
        boolean fieldOpen = false;
        for (ElementData element : elements) {
            if (isPlay(element) && isSearchField(element)) {
                fieldOpen = true;
            }
            if (isOtherSearch(element, context.results, context.maxBottom)) {
                context.hasSearchOther = true;
            }
        }
        context.suggestions = fieldOpen && !context.results;
        return context;
    }

    static String baseAlias(ElementData element, Context context) {
        String label = ElementData.lower(element.label());
        String subtitle = ElementData.lower(element.subtitle);
        String title = ElementData.lower(titleOf(element));
        String leaf = leaf(element.resourceId);
        String kind = AliasUniversal.packageKind(
                element.packageName, element.windowType);
        if (kind.equals("keyboard") || kind.equals("browser")
                || (kind.equals("phone") && title.matches("[0-9*#]([^0-9].*)?"))) {
            String universal = AliasUniversal.alias(element, context.maxBottom);
            if (!universal.isEmpty()
                    && (kind.equals("keyboard")
                    || universal.equals("address-bar")
                    || universal.startsWith("digit-"))) {
                return universal;
            }
        }

        if (isPlay(element)) {
            if (context.hasSearchOther
                    && isTabCandidate(element, context.maxBottom)) {
                return "tab-search";
            }
            if (isHeaderQuery(element, context.results)) {
                return "search-query";
            }
        }

        // Tombol filter pencarian (search_filter_*) bukan kolom
        // pencarian; jangan sampai merebut alias @search dari field.
        boolean searchLabel = label.equals("cari") || label.equals("search")
                || label.equals("telusuri") || label.equals("find")
                || title.equals("telusuri") || title.equals("search")
                || isExactPhrase(label, PLAY_PHRASES)
                || label.contains("atau cari") || label.contains("or search")
                || containsAny(subtitle, PLAY_PHRASES)
                || subtitle.contains("cari aplikasi")
                || subtitle.contains("search apps");
        if (!leaf.contains("filter") && !leaf.contains("chip")
                && (searchLeaf(leaf) || leaf.contains("search") || searchLabel
                || (element.editable && searchEvidence(element)))) {
            // Editable tanpa bukti pencarian tidak boleh jadi @search.
            if (!(element.editable && !searchEvidence(element))) {
                return "search";
            }
        }
        if ("com.whatsapp".equals(element.packageName)) {
            if (leaf.equals("entry") || leaf.equals("message_entry")
                    || leaf.equals("conversation_entry")
                    || label.equals("ketik pesan")
                    || label.equals("type a message")
                    || label.equals("message")) {
                return "message-input";
            }
            if (leaf.equals("send") || label.equals("kirim") || label.equals("send")) {
                return "send";
            }
            if (element.scrollable && (leaf.equals("list")
                    || leaf.equals("chat_list") || leaf.equals("conversations"))) {
                return "chat-list";
            }
            if (element.clickable && "row".equals(element.role) && !title.isEmpty()) {
                return "chat-" + slug(titleOf(element));
            }
        }
        if (isPlay(element)) {
            boolean installTitle = title.equals("instal")
                    || title.equals("install") || title.equals("pasang");
            String[] prefixes = {"@result-", "@app-", "@suggestion-"};
            for (String prefix : prefixes) {
                if (installTitle && element.parentRef.startsWith(prefix)) {
                    return "install-" + element.parentRef.substring(prefix.length());
                }
            }
            boolean appRow = !element.label().isEmpty()
                    || (element.subtitle != null
                            && (element.subtitle.contains("\n")
                                    || element.subtitle.contains(" · ")));
            boolean suggestionRow = context.suggestions
                    && ("row".equals(element.role) || "text".equals(element.role)
                            || "button".equals(element.role));
            boolean sectionTitle = title.equals("terkait penelusuran")
                    || title.equals("related to your search")
                    || title.equals("hasil penelusuran")
                    || title.equals("search results")
                    || isExactPhrase(title, PLAY_PHRASES);
            int width = element.bounds.width();
            if (element.clickable
                    && ("row".equals(element.role) || suggestionRow)
                    && !title.isEmpty() && appRow
                    && !installTitle
                    && !title.equals("buka") && !title.equals("open")
                    && !title.equals("cari") && !title.equals("search")
                    && !title.equals("telusuri") && !title.equals("find")
                    && !sectionTitle
                    && ("row".equals(element.role) || width == 0 || width >= 300)) {
                if (context.results) {
                    return "result-" + slug(titleOf(element));
                }
                if (context.suggestions) {
                    return "suggestion-" + slug(titleOf(element));
                }
                return "app-" + slug(titleOf(element));
            }
        }
        if (label.equals("kirim") || label.equals("send")) {
            return "send";
        }
        return AliasUniversal.alias(element, context.maxBottom);
    }

    private static final String[] CONTAINER_ACTIONS = {
            "install", "update", "open", "delete", "call", "send",
            "share", "download"};
    private static final String[] OWNER_PREFIXES = {
            "result-", "app-", "suggestion-", "chat-", "setting-",
            "contact-", "conversation-", "notification-", "file-",
            "folder-", "media-", "album-"};

    private static boolean isContainerAction(String action) {
        for (String candidate : CONTAINER_ACTIONS) {
            if (candidate.equals(action)) {
                return true;
            }
        }
        return false;
    }

    private static String actionOf(ElementData element) {
        String action = AliasUniversal.actionLabel(element.label());
        if (isContainerAction(action)) {
            return action;
        }
        action = AliasUniversal.actionLabel(titleOf(element));
        return isContainerAction(action) ? action : "";
    }

    /**
     * Petakan aksi label ke wadah klikabel terdekat. Play Store hasil
     * pencarian: row hasil > row klikabel tanpa label > view "Instal"
     * > text "Instal"; alias install menempel ke row klikabel tengah,
     * row hasil sendiri tidak ditimpa.
     */
    private static Map<Integer, String> containerActions(
            List<ElementData> elements, String[] provisional) {
        Map<Integer, String> actions = new HashMap<>();
        for (int i = 0; i < elements.size(); i++) {
            ElementData element = elements.get(i);
            String action = actionOf(element);
            if (action.isEmpty()) {
                continue;
            }
            int candidate = element.clickable ? i : -1;
            int parent = element.parentIndex;
            while (candidate < 0 && parent >= 0 && parent < elements.size()) {
                if (elements.get(parent).clickable) {
                    candidate = parent;
                }
                parent = elements.get(parent).parentIndex;
            }
            if (candidate < 0 || actions.containsKey(candidate)) {
                continue;
            }
            if (candidate != i) {
                boolean owner = false;
                for (String prefix : OWNER_PREFIXES) {
                    if (provisional[candidate].startsWith(prefix)) {
                        owner = true;
                        break;
                    }
                }
                if (owner) {
                    continue;
                }
            }
            actions.put(candidate, action);
        }
        return actions;
    }

    private static String unique(String alias, Set<String> used) {
        if (!used.contains(alias)) {
            return alias;
        }
        String stem = alias;
        int number = 2;
        int dot = alias.lastIndexOf('.');
        if (dot > 0) {
            try {
                number = Integer.parseInt(alias.substring(dot + 1)) + 1;
                stem = alias.substring(0, dot);
            } catch (NumberFormatException ignored) {
            }
        }
        String candidate = stem + "." + number;
        while (used.contains(candidate)) {
            number++;
            candidate = stem + "." + number;
        }
        return candidate;
    }

    /**
     * Beri internalId e1.. dan alias unik per snapshot. Alias
     * install-<slug> dihitung sesudah parentRef final pada fase
     * kedua; ref hasil dijamin unik dan invariant-nya di-assert.
     */
    public static void assign(List<ElementData> elements) {
        Context context = contextFor(elements);
        int size = elements.size();
        boolean[] deferred = new boolean[size];
        String[] bases = new String[size];
        Map<String, Integer> counts = new HashMap<>();
        int editableSearchCount = 0;
        String[] provisional = new String[size];
        for (int i = 0; i < size; i++) {
            ElementData element = elements.get(i);
            element.internalId = "e" + (i + 1);
            element.parentRef = "";
            element.alias = "";
            element.ref = "";
            provisional[i] = baseAlias(element, context);
        }
        Map<Integer, String> containerActions =
                containerActions(elements, provisional);
        for (int i = 0; i < size; i++) {
            ElementData element = elements.get(i);
            deferred[i] = containerActions.containsKey(i);
            bases[i] = deferred[i] ? "" : provisional[i];
            if (!bases[i].isEmpty()) {
                counts.merge(bases[i], 1, Integer::sum);
                if (bases[i].equals("search") && element.editable) {
                    editableSearchCount++;
                }
            }
        }

        Set<String> used = new HashSet<>();
        for (int i = 0; i < size; i++) {
            used.add("e" + (i + 1));
        }
        Map<String, Integer> seen = new HashMap<>();
        int searchEditableSeen = 0;
        int searchOtherSeen = 0;
        for (int i = 0; i < size; i++) {
            if (deferred[i]) {
                continue;
            }
            ElementData element = elements.get(i);
            String base = bases[i];
            if (base.isEmpty()) {
                element.alias = "";
            } else {
                int nth = seen.merge(base, 1, Integer::sum);
                String alias;
                if (counts.getOrDefault(base, 1) == 1) {
                    alias = base;
                } else if (base.equals("shutter") || base.equals("call")
                        || base.equals("backspace")
                        || base.equals("address-bar")
                        || base.equals("message-input")
                        || base.equals("send")) {
                    alias = nth == 1 ? base : base + "." + nth;
                } else if (base.equals("search") && editableSearchCount > 0) {
                    if (element.editable) {
                        searchEditableSeen++;
                        alias = searchEditableSeen == 1
                                ? "search" : "search." + searchEditableSeen;
                    } else {
                        searchOtherSeen++;
                        // Nomor non-editable mulai sesudah semua field
                        // editable: dua editable + tab tidak ganda .2.
                        alias = "search." + (editableSearchCount + searchOtherSeen);
                    }
                } else {
                    alias = base + "." + nth;
                }
                element.alias = unique(alias, used);
                used.add(element.alias);
            }
            element.ref = "@" + (element.alias.isEmpty()
                    ? element.internalId : element.alias);
        }

        // Fase kedua: aksi wadah dari slug pemilik yang sudah final.
        Map<String, Integer> deferredCounts = new HashMap<>();
        String[] deferredBases = new String[size];
        for (int i = 0; i < size; i++) {
            if (!deferred[i]) {
                continue;
            }
            ElementData element = elements.get(i);
            element.parentRef = parentRefOf(elements, element);
            String action = containerActions.get(i);
            String owner = "";
            int parent = element.parentIndex;
            while (parent >= 0 && parent < elements.size() && owner.isEmpty()) {
                ElementData ancestor = elements.get(parent);
                for (String prefix : new String[]{
                        "result-", "app-", "suggestion-"}) {
                    if (ancestor.alias.startsWith(prefix)) {
                        owner = ancestor.alias.substring(prefix.length());
                        break;
                    }
                }
                if (owner.isEmpty()) {
                    String title = titleOf(ancestor);
                    if (!title.isEmpty()
                            && AliasUniversal.actionLabel(title).isEmpty()) {
                        owner = slug(title);
                    }
                }
                parent = ancestor.parentIndex;
            }
            deferredBases[i] = owner.isEmpty() ? action : action + "-" + owner;
            deferredCounts.merge(deferredBases[i], 1, Integer::sum);
        }
        Map<String, Integer> deferredSeen = new HashMap<>();
        for (int i = 0; i < size; i++) {
            if (!deferred[i]) {
                continue;
            }
            ElementData element = elements.get(i);
            String base = deferredBases[i];
            if (base.isEmpty()) {
                element.alias = "";
            } else {
                int nth = deferredSeen.merge(base, 1, Integer::sum);
                String alias = deferredCounts.getOrDefault(base, 1) == 1
                        ? base : base + "." + nth;
                element.alias = unique(alias, used);
                used.add(element.alias);
            }
            element.ref = "@" + (element.alias.isEmpty()
                    ? element.internalId : element.alias);
        }

        for (ElementData element : elements) {
            element.parentRef = parentRefOf(elements, element);
        }
        Set<String> refs = new HashSet<>();
        for (ElementData element : elements) {
            if (!refs.add(element.ref)) {
                throw new IllegalStateException("ref tidak unik: " + element.ref);
            }
        }
    }

    private static String parentRefOf(List<ElementData> elements,
                                      ElementData element) {
        if (element.parentIndex >= 0 && element.parentIndex < elements.size()) {
            ElementData parent = elements.get(element.parentIndex);
            if (parent != element && parent.ref != null && !parent.ref.isEmpty()) {
                return parent.ref;
            }
        }
        return "";
    }
}
