package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class AffinityTest {

    private static final double EPS = 1e-9;

    // n=2, m=4.5 -> (2/6) * 1.5
    @Test
    void shrinksTwoFilmTagTowardsTheMean() {
        assertEquals(0.5, Affinity.shrunk(List.of(4.0, 5.0), 3.0, 4), EPS);
    }

    // Disliked tags push down: n=4, m=2.0 -> (4/8) * -1.0
    @Test
    void negativeTasteGivesNegativeAffinity() {
        assertEquals(-0.5, Affinity.shrunk(List.of(2.0, 2.0, 1.5, 2.5), 3.0, 4), EPS);
    }

    // Same deviation, more evidence, less shrinkage
    @Test
    void moreFilmsShrinkLess() {
        double few = Affinity.shrunk(List.of(4.0), 3.0, 4);
        double many = Affinity.shrunk(List.of(4.0, 4.0, 4.0, 4.0, 4.0, 4.0, 4.0, 4.0), 3.0, 4);

        assertEquals(0.2, few, EPS);
        assertEquals(2.0 / 3.0, many, EPS);
    }

    // Cold start: no ratings means no signal, not NaN
    @Test
    void unseenTagHasZeroAffinity() {
        assertEquals(0.0, Affinity.shrunk(List.of(), 3.0, 4), EPS);
    }
}
