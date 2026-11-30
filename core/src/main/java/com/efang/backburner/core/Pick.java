package com.efang.backburner.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/*
    One scored film and why. crowd + taste = predicted,
    and the namespace values add up to taste, so the card can't disagree with the ranking
 */
public record Pick(WatchlistEntry entry, double crowd, double taste, double predicted,
                   List<NamespaceWhy> namespaces, List<String> topTags) {

    static final int TAGS_PER_NAMESPACE = 3;
    static final int TOP_TAGS = 3;
    // Letterboxd's scale. The model is a straight line, so a film can score past either end
    static final double MIN_STARS = 0.5;
    static final double MAX_STARS = 5.0;

    public static Pick of(WatchlistEntry entry, TasteProfile profile, Weights w) {
        FilmDetails film = entry.film();
        List<NamespaceWhy> namespaces = new ArrayList<>();
        // tag -> what it adds to this film's score, for the front of the card
        List<Map.Entry<String, Double>> contributions = new ArrayList<>();

        for (Namespace ns : Namespace.values()) {
            if (w.of(ns) == 0) continue;
            List<String> tags = List.copyOf(new LinkedHashSet<>(film.tags(ns)));
            double value = w.scale() * w.of(ns) * Scorer.contribution(film, profile, ns);

            List<TagAffinity> strongest = tags.stream()
                    .map(t -> new TagAffinity(ns, t, profile.affinity(ns, t)))
                    .sorted(Comparator.comparingDouble((TagAffinity t) -> Math.abs(t.value())).reversed())
                    .limit(TAGS_PER_NAMESPACE)
                    .toList();
            namespaces.add(new NamespaceWhy(ns, value, strongest));

            // A tag's share of its namespace's average
            for (String t : tags) {
                contributions.add(Map.entry(t, w.scale() * w.of(ns) * profile.affinity(ns, t) / tags.size()));
            }
        }

        List<String> topTags = contributions.stream()
                .filter(c -> c.getValue() > 0)
                .sorted(Map.Entry.<String, Double>comparingByValue().reversed())
                .map(Map.Entry::getKey)
                .distinct()
                .limit(TOP_TAGS)
                .toList();

        double crowd = profile.baseline(film);
        double predicted = Scorer.predict(film, profile, w);
        return new Pick(entry, crowd, predicted - crowd, predicted, List.copyOf(namespaces), topTags);
    }

    /*
        The same pick held to 0.5-5 stars, for the card. Ranking keeps the raw scores, so two films
        shown at 5.0 stay in order. Taste and its bars shrink by the same factor to keep the sum true
     */
    public Pick onStarScale() {
        double c = Math.clamp(crowd, MIN_STARS, MAX_STARS);
        double p = Math.clamp(predicted, MIN_STARS, MAX_STARS);
        if (c == crowd && p == predicted) return this;

        double t = p - c;
        // Clamping never widens a gap, so this is between 0 and 1
        double shrink = taste == 0 ? 1 : t / taste;
        List<NamespaceWhy> shrunk = namespaces.stream()
                .map(ns -> new NamespaceWhy(ns.namespace(), ns.value() * shrink, ns.tags()))
                .toList();
        return new Pick(entry, c, t, p, shrunk, topTags);
    }
}