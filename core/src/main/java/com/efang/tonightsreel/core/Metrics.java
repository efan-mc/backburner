package com.efang.tonightsreel.core;

import java.util.Arrays;
import java.util.Comparator;
import java.util.stream.IntStream;

// Scoring metrics for the evaluation: Spearman (primary) and MAE
public final class Metrics {

    private Metrics() {}

    // Spearman = Pearson correlation of the ranks; ties get their average rank
    public static double spearman(double[] predicted, double[] actual) {
        return pearson(ranks(predicted), ranks(actual));
    }

    public static double mae(double[] predicted, double[] actual) {
        double sum = 0;
        for (int i = 0; i < predicted.length; i++) {
            sum += Math.abs(predicted[i] - actual[i]);
        }
        return sum / predicted.length;
    }

    // 1-based ranks; a run of equal values all get the mean of the ranks they span
    public static double[] ranks(double[] values) {
        Integer[] order = IntStream.range(0, values.length).boxed().toArray(Integer[]::new);
        Arrays.sort(order, Comparator.comparingDouble(i -> values[i]));

        double[] ranks = new double[values.length];
        int i = 0;
        while (i < order.length) {
            int j = i;
            while (j + 1 < order.length && values[order[j + 1]] == values[order[i]]) j++;
            double avg = (i + j) / 2.0 + 1; // positions i..j are ranks i+1..j+1
            for (int p = i; p <= j; p++) ranks[order[p]] = avg;
            i = j + 1;
        }
        return ranks;
    }

    // Zero variance
    private static double pearson(double[] x, double[] y) {
        double mx = Arrays.stream(x).average().orElse(0);
        double my = Arrays.stream(y).average().orElse(0);
        double cov = 0, vx = 0, vy = 0;
        for (int i = 0; i < x.length; i++) {
            cov += (x[i] - mx) * (y[i] - my);
            vx += (x[i] - mx) * (x[i] - mx);
            vy += (y[i] - my) * (y[i] - my);
        }
        if (vx == 0 || vy == 0) return 0.0;
        return cov / Math.sqrt(vx * vy);
    }
}
