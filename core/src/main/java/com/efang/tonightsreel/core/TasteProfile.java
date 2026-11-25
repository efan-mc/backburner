package com.efang.tonightsreel.core;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;

/*
    One user's taste, measured against the crowd.
    baseline(f) = alpha + beta * tmdb   least-squares line, crowd rating -> your stars
    a(t)        = shrunk mean of (rating - baseline) over films carrying t
 */
public record TasteProfile(double mu, double alpha, double beta, int rated,
                           Map<Namespace, Map<String, Double>> affinities,
                           Map<Namespace, Map<String, Integer>> counts) {

    // Below this many TMDB-rated films a fitted slope is noise, so the prior slope is used
    public static final int MIN_VOTED = 20;

    // One star per two TMDB points: the slope of "tmdb / 2", used until the data can argue otherwise
    static final double PRIOR_BETA = 0.5;

    public static TasteProfile build(List<Rated> training, int k) {
        double mu = training.stream().mapToDouble(Rated::rating).average().orElse(0);
        double[] line = fitCrowdLine(training);
        TasteProfile noTaste = new TasteProfile(mu, line[0], line[1], training.size(), Map.of(), Map.of());

        // namespace -> tag -> every residual of a film carrying that tag
        Map<Namespace, Map<String, List<Double>>> residualsByTag = new EnumMap<>(Namespace.class);
        for (Namespace ns : Namespace.values()) {
            residualsByTag.put(ns, new HashMap<>());
        }
        for (Rated r : training) {
            double residual = r.rating() - noTaste.baseline(r.filmDetails());
            for (Namespace ns : Namespace.values()) {
                // Set so a tag repeated on one film is one piece of evidence
                for (String tag : new LinkedHashSet<>(r.filmDetails().tags(ns))) {
                    residualsByTag.get(ns)
                            .computeIfAbsent(tag, t -> new ArrayList<>())
                            .add(residual);
                }
            }
        }

        // 0 is the mean they shrink towards
        Map<Namespace, Map<String, Double>> affinities = new EnumMap<>(Namespace.class);
        Map<Namespace, Map<String, Integer>> counts = new EnumMap<>(Namespace.class);
        residualsByTag.forEach((ns, byTag) -> {
            Map<String, Double> a = new HashMap<>();
            Map<String, Integer> n = new HashMap<>();
            byTag.forEach((tag, residuals) -> {
                a.put(tag, Affinity.shrunk(residuals, 0.0, k));
                n.put(tag, residuals.size());
            });
            affinities.put(ns, a);
            counts.put(ns, n);
        });
        return new TasteProfile(mu, line[0], line[1], training.size(), affinities, counts);
    }

    // What the crowd alone predicts you'd rate it; no TMDB votes -> mu
    public double baseline(FilmDetails film) {
        return film.voteAverage() > 0 ? alpha + beta * film.voteAverage() : mu;
    }

    // Unseen tag -> 0, same as a tag with no evidence
    public double affinity(Namespace ns, String tag) {
        return affinities.getOrDefault(ns, Map.of()).getOrDefault(tag, 0.0);
    }

    // How many rated films carry the tag
    public int count(Namespace ns, String tag) {
        return counts.getOrDefault(ns, Map.of()).getOrDefault(tag, 0);
    }

    /*
        The n tags you rate furthest above (higher) or below the crowd.
        minCount keeps out tags from one or two films, which are mostly luck
     */
    public List<TagAffinity> strongest(Collection<Namespace> namespaces, int minCount, int n, boolean higher) {
        Comparator<TagAffinity> byValue = Comparator.comparingDouble(TagAffinity::value);
        return namespaces.stream()
                .flatMap(ns -> affinities.getOrDefault(ns, Map.of()).entrySet().stream()
                        .filter(e -> count(ns, e.getKey()) >= minCount)
                        .map(e -> new TagAffinity(ns, e.getKey(), e.getValue())))
                .filter(t -> higher ? t.value() > 0 : t.value() < 0)
                .sorted(higher ? byValue.reversed() : byValue)
                .limit(n)
                .toList();
    }

    /*
        Ordinary least squares of rating on tmdb rating, films with votes only. Returns {alpha, beta}.
        No ratings      -> tmdb / 2, the crowd alone
        Under MIN_VOTED -> prior slope through the user's mean point (a 2-film slope can be anything)
        Flat crowd      -> same, since there is no slope to fit
     */
    private static double[] fitCrowdLine(List<Rated> training) {
        List<Rated> voted = training.stream()
                .filter(r -> r.filmDetails().voteAverage() > 0)
                .toList();
        if (voted.isEmpty()) return new double[]{0, PRIOR_BETA};

        double mx = voted.stream().mapToDouble(r -> r.filmDetails().voteAverage()).average().orElseThrow();
        double my = voted.stream().mapToDouble(Rated::rating).average().orElseThrow();
        if (voted.size() < MIN_VOTED) return priorLineThrough(mx, my);

        double cov = 0, var = 0;
        for (Rated r : voted) {
            double dx = r.filmDetails().voteAverage() - mx;
            cov += dx * (r.rating() - my);
            var += dx * dx;
        }
        if (var == 0) return priorLineThrough(mx, my);

        double beta = cov / var;
        return new double[]{my - beta * mx, beta};
    }

    private static double[] priorLineThrough(double mx, double my) {
        return new double[]{my - PRIOR_BETA * mx, PRIOR_BETA};
    }
}
