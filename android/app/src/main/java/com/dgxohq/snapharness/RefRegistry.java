package com.dgxohq.snapharness;

import java.util.ArrayList;
import java.util.List;

/** Generasi snapshot dan validasi ref; cermin sh_core/refstore.py. */
public final class RefRegistry {
    public static final class StaleRef extends Exception {
        public final String reason;
        public final List<ElementData> fresh;
        public final int freshGeneration;

        StaleRef(String reason, List<ElementData> fresh, int freshGeneration) {
            super(reason);
            this.reason = reason;
            this.fresh = fresh;
            this.freshGeneration = freshGeneration;
        }
    }

    private int generation;
    private List<ElementData> current = new ArrayList<>();

    public synchronized int capture(List<ElementData> elements) {
        generation++;
        current = elements;
        return generation;
    }

    public synchronized int generation() {
        return generation;
    }

    private static boolean boundsClose(ElementData a, ElementData b) {
        int height = Math.max(1, Math.max(a.bounds.height(), b.bounds.height()));
        int width = Math.max(1, Math.max(a.bounds.width(), b.bounds.width()));
        return Math.abs(a.bounds.centerX() - b.bounds.centerX()) <= Math.max(80, width)
                && Math.abs(a.bounds.centerY() - b.bounds.centerY())
                <= Math.max(80, height * 2);
    }

    private static double centerDistance(ElementData a, ElementData b) {
        double dx = a.bounds.centerX() - b.bounds.centerX();
        double dy = a.bounds.centerY() - b.bounds.centerY();
        return Math.sqrt(dx * dx + dy * dy);
    }

    public synchronized ElementData resolve(String ref, List<ElementData> fresh)
            throws StaleRef {
        ElementData wanted = null;
        for (ElementData element : current) {
            if (element.ref.equals(ref) || ("@" + element.internalId).equals(ref)) {
                wanted = element;
                break;
            }
        }
        int freshGeneration = capture(fresh);
        if (wanted == null) {
            throw new StaleRef("ref tidak dikenal", fresh, freshGeneration);
        }
        List<ElementData> candidates = new ArrayList<>();
        for (ElementData element : fresh) {
            if (element.coreKey().equals(wanted.coreKey())
                    && boundsClose(wanted, element)) {
                candidates.add(element);
            }
        }
        if (candidates.isEmpty()) {
            throw new StaleRef("elemen hilang atau berubah", fresh, freshGeneration);
        }
        // Elemen identik berderet (tombol "Mengobrol" tiap saran kontak)
        // dipetakan ke kandidat yang jelas paling dekat dengan bounds
        // asal; ambigu hanya bila jarak kandidat terdekat seri.
        ElementData target = wanted;
        candidates.sort((a, b) -> Double.compare(
                centerDistance(target, a), centerDistance(target, b)));
        if (candidates.size() > 1) {
            double nearest = centerDistance(wanted, candidates.get(0));
            double second = centerDistance(wanted, candidates.get(1));
            if (second - nearest <= 24) {
                throw new StaleRef("kandidat ambigu", fresh, freshGeneration);
            }
        }
        return candidates.get(0);
    }
}
