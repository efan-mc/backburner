package com.efang.tonightsreel.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;

/*
    "Because you rated": films you rated above your own average that share the tags lifting this pick.
    The why-panel says which tags push it up, this shows the films that taught the model those tags
 */
public final class Evidence {

    static final int TAGS_SHOWN = 2;

    private Evidence() {}

    public static List<RatedEvidence> becauseYouRated(FilmDetails film, List<Rated> rated, TasteProfile profile,
                                                      Weights w, int limit) {
        record Scored(RatedEvidence evidence, double score) {}
        List<Scored> scored = new ArrayList<>();

        for (Rated r : rated) {
            if (r.rating() < profile.mu()) continue;
            // Each shared tag that you rate up, weighted the way the score weights its namespace
            List<TagAffinity> shared = new ArrayList<>();
            for (Namespace ns : Namespace.values()) {
                if (w.of(ns) == 0) continue;
                LinkedHashSet<String> theirs = new LinkedHashSet<>(r.filmDetails().tags(ns));
                for (String tag : new LinkedHashSet<>(film.tags(ns))) {
                    double a = profile.affinity(ns, tag);
                    if (a > 0 && theirs.contains(tag)) shared.add(new TagAffinity(ns, tag, w.of(ns) * a));
                }
            }
            if (shared.isEmpty()) continue;

            shared.sort(Comparator.comparingDouble(TagAffinity::value).reversed());
            double score = shared.stream().mapToDouble(TagAffinity::value).sum();
            List<String> tags = shared.stream().map(TagAffinity::tag).limit(TAGS_SHOWN).toList();
            scored.add(new Scored(new RatedEvidence(r.filmDetails().tmdbId(), r.rating(), tags), score));
        }

        return scored.stream()
                .sorted(Comparator.comparingDouble(Scored::score).reversed()
                        .thenComparing(s -> s.evidence().rating(), Comparator.reverseOrder()))
                .limit(limit)
                .map(Scored::evidence)
                .toList();
    }
}
