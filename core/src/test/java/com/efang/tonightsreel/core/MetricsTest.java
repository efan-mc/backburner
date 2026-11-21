package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

public class MetricsTest {

    private static final double EPS = 1e-9;

    // Ties share the average of the ranks they span
    @Test
    void tiedValuesGetAverageRank() {
        assertArrayEquals(new double[]{2.5, 1.0, 2.5, 4.0},
                Metrics.ranks(new double[]{3.0, 1.0, 3.0, 9.0}), EPS);
    }

    // Spearman only cares about order, not spacing
    @Test
    void monotonicButNonLinearIsPerfect() {
        assertEquals(1.0, Metrics.spearman(
                new double[]{1, 2, 3, 4}, new double[]{1, 10, 100, 1000}), EPS);
    }

    @Test
    void reversedOrderIsMinusOne() {
        assertEquals(-1.0, Metrics.spearman(
                new double[]{1, 2, 3, 4}, new double[]{4, 3, 2, 1}), EPS);
    }

    // Ranks x = [1, 2.5, 2.5, 4] vs y = [1, 2, 3, 4] -> 3 / sqrt(10)
    @Test
    void tiesAreHandled() {
        assertEquals(3 / Math.sqrt(10), Metrics.spearman(
                new double[]{1, 2, 2, 3}, new double[]{1, 2, 3, 4}), EPS);
    }

    // Predicting mu for everything carries no ranking information
    @Test
    void constantPredictionsScoreZero() {
        assertEquals(0.0, Metrics.spearman(
                new double[]{3.3, 3.3, 3.3}, new double[]{1, 4, 5}), EPS);
    }

    @Test
    void maeIsMeanAbsoluteError() {
        assertEquals(0.5, Metrics.mae(new double[]{3, 4, 5}, new double[]{3.5, 3.5, 5.5}), EPS);
    }
}
