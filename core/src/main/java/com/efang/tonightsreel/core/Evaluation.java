package com.efang.tonightsreel.core;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.function.ToDoubleFunction;
import java.util.stream.IntStream;

/*
    5-fold cross-validation of the taste model.
    Every number a fold reports comes from a profile built on the OTHER folds,
    so no film's own rating ever leaks into its prediction.
 */
public final class Evaluation {
    public static final int FOLDS = 5;
    public static final long SEED = 42;

    private Evaluation() {}

    public record Fit(Weights weights, double spearman) {}

    // Shuffled with a fixed seed, dealt round-robin so sizes differ by at most 1
    public static List<List<Rated>> folds(List<Rated> all, int k, long seed) {
        List<Rated> shuffled = new ArrayList<>(all);
        Collections.shuffle(shuffled, new Random(seed));
        List<List<Rated>> folds = new ArrayList<>();
        for (int i = 0; i < k; i++) folds.add(new ArrayList<>());
        for (int i = 0; i < shuffled.size(); i++) folds.get(i % k).add(shuffled.get(i));
        return folds;
    }

    // Every fold except the held-out one
    static List<Rated> training(List<List<Rated>> folds, int heldOut) {
        List<Rated> train = new ArrayList<>();
        for (int i = 0; i < folds.size(); i++) {
            if (i != heldOut) train.addAll(folds.get(i));
        }
        return train;
    }

    // Mean held-out Spearman for every weight in the grid
    public static double[] scoreGrid(List<Rated> data, List<Weights> grid, int k, long seed, int shrink) {
        double[] total = new double[grid.size()];
        List<List<Rated>> folds = folds(data, k, seed);
        for (int f = 0; f < k; f++) {
            List<Rated> test = folds.get(f);
            TasteProfile profile = TasteProfile.build(training(folds, f), shrink);

            // A film's per-namespace contributions don't depend on the weights,
            // so compute them once and each weight is just a dot product
            double[][] contrib = new double[test.size()][];
            double[] baseline = new double[test.size()];
            for (int i = 0; i < test.size(); i++) {
                contrib[i] = contributions(test.get(i).filmDetails(), profile);
                baseline[i] = profile.baseline(test.get(i).filmDetails());
            }
            double[] actual = ratings(test);

            for (int w = 0; w < grid.size(); w++) {
                Weights weights = grid.get(w);
                double[] predicted = new double[test.size()];
                for (int i = 0; i < test.size(); i++) {
                    predicted[i] = baseline[i] + weights.scale() * dot(weights, contrib[i]);
                }
                total[w] += Metrics.spearman(predicted, actual);
            }
        }
        for (int w = 0; w < total.length; w++) total[w] /= k;
        return total;
    }

    // Highest mean held-out Spearman; first in grid order wins a tie
    public static Fit bestWeights(List<Rated> data, List<Weights> grid, int k, long seed, int shrink) {
        double[] scores = scoreGrid(data, grid, k, seed, shrink);
        int best = 0;
        for (int w = 1; w < scores.length; w++) {
            if (scores[w] > scores[best]) best = w;
        }
        return new Fit(grid.get(best), scores[best]);
    }

    private static double[] contributions(FilmDetails film, TasteProfile profile) {
        Namespace[] all = Namespace.values();
        double[] c = new double[all.length];
        for (int n = 0; n < all.length; n++) c[n] = Scorer.contribution(film, profile, all[n]);
        return c;
    }

    private static double dot(Weights w, double[] contrib) {
        Namespace[] all = Namespace.values();
        double sum = 0;
        for (int n = 0; n < all.length; n++) sum += w.of(all[n]) * contrib[n];
        return sum;
    }

    private static double[] ratings(List<Rated> films) {
        return films.stream().mapToDouble(Rated::rating).toArray();
    }

    private static double[] predict(List<Rated> films, ToDoubleFunction<FilmDetails> model) {
        return films.stream().mapToDouble(r -> model.applyAsDouble(r.filmDetails())).toArray();
    }

    /*
        Nested CV: the outer folds measure, the inner folds choose weights.
        Choosing weights on the same folds you report would overstate the score,
        since the best of 286 tries is partly luck.
     */
    // Taste strengths tried; 0 is the crowd line alone
    static final double[] SCALES = {0, 0.5, 1, 1.5, 2, 3, 4, 6, 8};

    public static void report(List<Rated> all) {
        List<Weights> grid = Weights.grid(10, SCALES);
        List<List<Rated>> outer = folds(all, FOLDS, SEED);
        String[] names = {"model", "global mean", "decade mean", "tmdb rating", "crowd line"};
        double[][] spearman = new double[names.length][FOLDS];
        double[][] mae = new double[names.length][FOLDS];
        List<Weights> chosen = new ArrayList<>();

        for (int f = 0; f < FOLDS; f++) {
            List<Rated> train = training(outer, f);
            List<Rated> test = outer.get(f);
            double[] actual = ratings(test);

            Weights w = bestWeights(train, grid, FOLDS, SEED, Affinity.K).weights();
            chosen.add(w);
            TasteProfile profile = TasteProfile.build(train, Affinity.K);
            Map<String, Double> decadeMeans = decadeMeans(train);

            List<double[]> predictions = List.of(
                    predict(test, film -> Scorer.predict(film, profile, w)),
                    predict(test, film -> profile.mu()),
                    predict(test, film -> film.tags(Namespace.DECADE).stream()
                            .findFirst().map(d -> decadeMeans.getOrDefault(d, profile.mu()))
                            .orElse(profile.mu())),
                    // TMDB is out of 10; halved so MAE is on the same 0-5 scale
                    predict(test, film -> film.voteAverage() / 2),
                    // TMDB fitted onto your scale: the model with taste switched off
                    predict(test, profile::baseline));

            for (int m = 0; m < names.length; m++) {
                spearman[m][f] = Metrics.spearman(predictions.get(m), actual);
                mae[m][f] = Metrics.mae(predictions.get(m), actual);
            }
        }

        System.out.printf("%n=== Evaluation: %d films, %d-fold nested CV, k=%d ===%n",
                all.size(), FOLDS, Affinity.K);
        System.out.printf("%-14s %-18s %-18s%n", "", "spearman", "MAE");
        for (int m = 0; m < names.length; m++) {
            System.out.printf("%-14s %.3f ± %.3f      %.3f ± %.3f%n", names[m],
                    mean(spearman[m]), sd(spearman[m]), mean(mae[m]), sd(mae[m]));
        }

        // Same test films for both, so the per-fold difference is a paired comparison
        System.out.println("\n Weights chosen per outer fold (model - crowd line)");
        double[] gain = new double[FOLDS];
        int positive = 0;
        for (int f = 0; f < FOLDS; f++) {
            gain[f] = spearman[0][f] - spearman[4][f];
            if (gain[f] > 0) positive++;
            System.out.printf("fold %d  %s  %+.3f%n", f + 1, chosen.get(f), gain[f]);
        }
        System.out.printf("mean gain %+.3f ± %.3f, positive in %d/%d folds%n",
                mean(gain), sd(gain), positive, FOLDS);

        // Final weights for the app: plain 5-fold CV over everything
        double[] scores = scoreGrid(all, grid, FOLDS, SEED, Affinity.K);
        List<Integer> order = IntStream.range(0, grid.size()).boxed()
                .sorted(Comparator.comparingDouble((Integer i) -> scores[i]).reversed())
                .toList();
        System.out.println("\n Top weights over all films (these ship)");
        for (int i : order.subList(0, 5)) {
            System.out.printf("%s  spearman %.3f%n", grid.get(i), scores[i]);
        }

        System.out.println("\n Shrinkage strength k (best weights at each)");
        for (int k : new int[]{1, 2, 4, 8, 16}) {
            Fit fit = bestWeights(all, grid, FOLDS, SEED, k);
            System.out.printf("k=%-3d %s  spearman %.3f%n", k, fit.weights(), fit.spearman());
        }

        printAffinities(TasteProfile.build(all, Affinity.K));
    }

    // Top and bottom tags per namespace, a sanity check that the model found real taste
    private static void printAffinities(TasteProfile profile) {
        System.out.printf("%n Affinities vs the crowd (mu = %.3f, baseline = %.3f + %.3f * tmdb)%n",
                profile.mu(), profile.alpha(), profile.beta());
        for (Namespace ns : Namespace.values()) {
            List<Map.Entry<String, Double>> sorted = profile.affinities().get(ns).entrySet().stream()
                    .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                    .toList();
            System.out.printf("%s (%d tags)%n", ns, sorted.size());
            int n = Math.min(5, sorted.size());
            for (var e : sorted.subList(0, n)) System.out.printf("   %+.3f  %s%n", e.getValue(), e.getKey());
            System.out.println("   ...");
            for (var e : sorted.subList(sorted.size() - n, sorted.size())) {
                System.out.printf("   %+.3f  %s%n", e.getValue(), e.getKey());
            }
        }
    }

    // Raw mean rating per decade, the decade baseline
    private static Map<String, Double> decadeMeans(List<Rated> train) {
        Map<String, List<Double>> byDecade = new HashMap<>();
        for (Rated r : train) {
            for (String d : r.filmDetails().tags(Namespace.DECADE)) {
                byDecade.computeIfAbsent(d, x -> new ArrayList<>()).add(r.rating());
            }
        }
        Map<String, Double> means = new HashMap<>();
        byDecade.forEach((d, rs) -> means.put(d,
                rs.stream().mapToDouble(Double::doubleValue).average().orElseThrow()));
        return means;
    }

    private static double mean(double[] xs) {
        double s = 0;
        for (double x : xs) s += x;
        return s / xs.length;
    }

    // Sample standard deviation across folds
    private static double sd(double[] xs) {
        double m = mean(xs), s = 0;
        for (double x : xs) s += (x - m) * (x - m);
        return Math.sqrt(s / (xs.length - 1));
    }
}
