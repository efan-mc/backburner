package com.efang.tonightsreel.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Random;
import java.util.Set;

/*
    Deals picks from the best films instead of always the same order.
    Takes the top CANDIDATES by predicted, then samples MAX_PICKS of them without replacement,
    each weighted exp(predicted / TEMPERATURE). Better films usually come first
 */
public final class Dealer {

    static final int CANDIDATES = 24;
    static final int MAX_PICKS = 8;
    // Stars. A film 0.3 below another is e^-1 as likely to be drawn
    static final double TEMPERATURE = 0.3;
    // Under this spread the taste isn't separating anything (spec 5.4)
    static final double LOW_SIGNAL_SPREAD = 0.25;

    private Dealer() {}

    // pinned is a shared pick's tmdb id, null for a normal deal
    public static Picks deal(List<WatchlistEntry> pool, TasteProfile profile, Weights w,
                             Set<Integer> exclude, Integer pinned, Random random) {
        List<Pick> scored = pool.stream().map(e -> Pick.of(e, profile, w)).toList();
        Signal signal = signal(scored, profile);

        List<Pick> picks = new ArrayList<>();
        List<Pick> left = new ArrayList<>();
        for (Pick p : scored) {
            int id = p.entry().film().tmdbId();
            if (exclude.contains(id)) continue;
            if (pinned != null && id == pinned && picks.isEmpty()) picks.add(p);
            else left.add(p);
        }

        List<Pick> candidates = left.stream()
                .sorted(Comparator.comparingDouble(Pick::predicted).reversed())
                .limit(CANDIDATES)
                .toList();
        picks.addAll(sample(candidates, MAX_PICKS - picks.size(), random));
        return new Picks(signal, picks);
    }

    /*
        Gumbel top-k: add Gumbel noise to predicted / T and keep the k largest.
        Same result as drawing one at a time with softmax odds and removing each pick, in one sort
     */
    private static List<Pick> sample(List<Pick> candidates, int k, Random random) {
        record Keyed(Pick pick, double key) {}
        return candidates.stream()
                .map(p -> new Keyed(p, p.predicted() / TEMPERATURE + gumbel(random)))
                .sorted(Comparator.comparingDouble(Keyed::key).reversed())
                .limit(k)
                .map(Keyed::pick)
                .toList();
    }

    private static double gumbel(Random random) {
        // nextDouble can return 0, and log(0) is -infinity
        double u = Math.max(random.nextDouble(), Double.MIN_VALUE);
        return -Math.log(-Math.log(u));
    }

    // Measured on the whole pool before excludes, so passing on films can't change the message
    private static Signal signal(List<Pick> scored, TasteProfile profile) {
        if (profile.rated() == 0) return Signal.COLD_START;
        if (scored.size() < 2) return Signal.NORMAL;
        double max = scored.stream().mapToDouble(Pick::predicted).max().orElseThrow();
        double min = scored.stream().mapToDouble(Pick::predicted).min().orElseThrow();
        return max - min < LOW_SIGNAL_SPREAD ? Signal.LOW_SIGNAL : Signal.NORMAL;
    }
}