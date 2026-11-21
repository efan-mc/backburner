package com.efang.tonightsreel.core;

import java.util.LinkedHashSet;
import java.util.Set;

/*
    predicted(f) = baseline(f) + scale * sum over namespaces of w_ns * avg a(tags of f in ns)
    Average within a namespace, never sum, or tag-rich films win on count
 */
public final class Scorer {

    private Scorer() {}

    public static double predict(FilmDetails film, TasteProfile profile, Weights w) {
        double taste = 0;
        for (Namespace ns : Namespace.values()) {
            taste += w.of(ns) * contribution(film, profile, ns);
        }
        return profile.baseline(film) + w.scale() * taste;
    }

    // Average affinity of the film's tags in one namespace, 0 if it has none
    public static double contribution(FilmDetails film, TasteProfile profile, Namespace ns) {
        Set<String> tags = new LinkedHashSet<>(film.tags(ns));
        return tags.stream()
                .mapToDouble(t -> profile.affinity(ns, t))
                .average()
                .orElse(0.0);
    }
}
