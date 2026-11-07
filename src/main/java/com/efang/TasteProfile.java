package com.efang;

import java.util.ArrayList;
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
public record TasteProfile(double mu, double alpha, double beta,
                           Map<Namespace, Map<String, Double>> affinities) {

    public static TasteProfile build(List<Rated> training, int k) {
        double mu = training.stream().mapToDouble(Rated::rating).average().orElse(0);
        double[] line = fitCrowdLine(training, mu);
        TasteProfile noTaste = new TasteProfile(mu, line[0], line[1], Map.of());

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
        residualsByTag.forEach((ns, byTag) -> {
            Map<String, Double> a = new HashMap<>();
            byTag.forEach((tag, residuals) -> a.put(tag, Affinity.shrunk(residuals, 0.0, k)));
            affinities.put(ns, a);
        });
        return new TasteProfile(mu, line[0], line[1], affinities);
    }

    // What the crowd alone predicts you'd rate it; no TMDB votes -> mu
    public double baseline(FilmDetails film) {
        return film.voteAverage() > 0 ? alpha + beta * film.voteAverage() : mu;
    }

    // Unseen tag -> 0, same as a tag with no evidence
    public double affinity(Namespace ns, String tag) {
        return affinities.getOrDefault(ns, Map.of()).getOrDefault(tag, 0.0);
    }

    // Ordinary least squares of rating on tmdb rating, films with votes only
    // Returns {alpha, beta}; flat or missing crowd data -> {mu, 0}
    private static double[] fitCrowdLine(List<Rated> training, double mu) {
        List<Rated> voted = training.stream()
                .filter(r -> r.filmDetails().voteAverage() > 0)
                .toList();
        if (voted.size() < 2) return new double[]{mu, 0};

        double mx = voted.stream().mapToDouble(r -> r.filmDetails().voteAverage()).average().orElseThrow();
        double my = voted.stream().mapToDouble(Rated::rating).average().orElseThrow();
        double cov = 0, var = 0;
        for (Rated r : voted) {
            double dx = r.filmDetails().voteAverage() - mx;
            cov += dx * (r.rating() - my);
            var += dx * dx;
        }
        if (var == 0) return new double[]{mu, 0};

        double beta = cov / var;
        return new double[]{my - beta * mx, beta};
    }
}
