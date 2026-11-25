package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class ScorerTest {

    private static final double EPS = 1e-9;

    private static FilmDetails film(List<String> genres, List<String> keywords) {
        return new FilmDetails(0, "2000-01-01", 7.0, genres, keywords, List.of("X"));
    }

    // mu = 4.0; heist: n=2, m=4.5 -> 1/6; Crime: 1/6; Drama: -0.2
    private static final TasteProfile PROFILE = TasteProfile.build(List.of(
            new Rated(film(List.of("Crime"), List.of("heist")), 5.0),
            new Rated(film(List.of("Crime"), List.of("heist")), 4.0),
            new Rated(new FilmDetails(0, "1975-01-01", 7.0,
                    List.of("Drama"), List.of("london"), List.of("Y")), 3.0)), 4);

    @Test
    void simplexGridHas286WeightsSummingToOne() {
        List<Weights> grid = Weights.simplex(10);

        assertEquals(286, grid.size());
        for (Weights w : grid) {
            assertEquals(1.0, w.genre() + w.keyword() + w.decade() + w.director(), EPS);
        }
        assertTrue(grid.contains(new Weights(1.0, 0.0, 0.0, 0.0)));
    }

    // Unseen "hitman" counts as 0 in the average: (1/6 + 0) / 2
    @Test
    void averagesWithinNamespace() {
        Weights keywordOnly = new Weights(0, 1, 0, 0);
        FilmDetails f = film(List.of(), List.of("heist", "hitman"));

        assertEquals(4.0 + 1.0 / 12, Scorer.predict(f, PROFILE, keywordOnly), EPS);
    }

    // Many tags must not beat few tags just by count
    @Test
    void tagCountDoesNotInflateScore() {
        Weights genreOnly = new Weights(1, 0, 0, 0);

        double one = Scorer.predict(film(List.of("Crime"), List.of()), PROFILE, genreOnly);
        double two = Scorer.predict(film(List.of("Crime", "Crime"), List.of()), PROFILE, genreOnly);

        assertEquals(one, two, EPS);
    }

    @Test
    void weightedSumAcrossNamespaces() {
        // genre avg (1/6 - 0.2)/2 = -1/60, keyword 1/6, decade 2000s 1/6, director X 1/6
        FilmDetails f = film(List.of("Crime", "Drama"), List.of("heist"));
        Weights w = new Weights(0.5, 0.2, 0.2, 0.1);

        double expected = 4.0 + 0.5 * (-1.0 / 60) + 0.2 / 6 + 0.2 / 6 + 0.1 / 6;
        assertEquals(expected, Scorer.predict(f, PROFILE, w), EPS);
    }

    // Scale 0 switches taste off: prediction is the crowd baseline alone
    @Test
    void zeroScaleIsTheBaseline() {
        FilmDetails f = film(List.of("Crime"), List.of("heist"));
        Weights off = new Weights(0.25, 0.25, 0.25, 0.25, 0.0);

        assertEquals(PROFILE.baseline(f), Scorer.predict(f, PROFILE, off), EPS);
    }

    @Test
    void scaleMultipliesTheTasteTerm() {
        FilmDetails f = film(List.of(), List.of("heist"));

        assertEquals(4.0 + 3.0 / 6, Scorer.predict(f, PROFILE, new Weights(0, 1, 0, 0, 3.0)), EPS);
    }

    @Test
    void gridCrossesSimplexWithScales() {
        List<Weights> grid = Weights.grid(10, 0.0, 1.0, 2.0);

        assertEquals(3 * 286, grid.size());
        assertTrue(grid.contains(new Weights(1, 0, 0, 0, 2.0)));
    }

    // No ratings -> every film predicted at mu
    @Test
    void emptyNamespaceContributesNothing() {
        Weights keywordOnly = new Weights(0, 1, 0, 0);

        assertEquals(4.0, Scorer.predict(film(List.of("Crime"), List.of()), PROFILE, keywordOnly), EPS);
    }

    // The weights the evaluation chose (spec 11.1)
    @Test
    void shippedWeights() {
        assertEquals(new Weights(0.3, 0.4, 0.0, 0.3, 4.0), Weights.SHIPPED);
    }
}
