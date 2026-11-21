package com.efang.tonightsreel.core;

import java.util.List;

/*
    a(t) = (n / (n + k)) * (m_t - mu)
    Few films -> pulled towards 0, so long-tail tags self-regulate
 */
public final class Affinity {
    public static final int K = 4;

    private Affinity() {}

    // ratings = every rating of a film carrying the tag
    public static double shrunk(List<Double> ratings, double mu, int k) {
        int n = ratings.size();
        if (n == 0) return 0.0; // unseen tag, no signal

        double mean = ratings.stream().mapToDouble(Double::doubleValue).average().orElseThrow();
        return ((double) n / (n + k)) * (mean - mu);
    }
}
