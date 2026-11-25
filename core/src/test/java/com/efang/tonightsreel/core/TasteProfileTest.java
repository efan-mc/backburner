package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TasteProfileTest {

    private static final double EPS = 1e-9;

    private static Rated rated(double stars, String date, List<String> genres,
                               List<String> keywords, String director) {
        return new Rated(new FilmDetails(0, date, 7.0, genres, keywords, List.of(director)), stars);
    }

    // mu = 4.0 across the three films
    private static final List<Rated> TRAINING = List.of(
            rated(5.0, "2000-01-01", List.of("Crime"), List.of("heist"), "X"),
            rated(4.0, "2005-01-01", List.of("Crime"), List.of("heist", "london"), "Y"),
            rated(3.0, "1975-01-01", List.of("Drama"), List.of("london"), "Y"));

    @Test
    void muIsTheMeanOfTrainingRatings() {
        assertEquals(4.0, TasteProfile.build(TRAINING, 4).mu(), EPS);
    }

    // Crime: n=2, m=4.5 -> (2/6) * 0.5
    @Test
    void affinityIsShrunkPerTag() {
        TasteProfile p = TasteProfile.build(TRAINING, 4);

        assertEquals(1.0 / 6, p.affinity(Namespace.GENRE, "Crime"), EPS);
        assertEquals(-0.2, p.affinity(Namespace.GENRE, "Drama"), EPS);
        assertEquals(-1.0 / 6, p.affinity(Namespace.KEYWORD, "london"), EPS);
        assertEquals(1.0 / 6, p.affinity(Namespace.DECADE, "2000s"), EPS);
        assertEquals(-1.0 / 6, p.affinity(Namespace.DIRECTOR, "Y"), EPS);
    }

    // Same name in two namespaces must not collide
    @Test
    void namespacesAreSeparate() {
        TasteProfile p = TasteProfile.build(TRAINING, 4);

        assertEquals(0.0, p.affinity(Namespace.KEYWORD, "Crime"), EPS);
    }

    @Test
    void unseenTagIsZero() {
        assertEquals(0.0, TasteProfile.build(TRAINING, 4).affinity(Namespace.KEYWORD, "hitman"), EPS);
    }

    // A tag listed twice on one film is one piece of evidence, not two
    @Test
    void duplicateTagOnOneFilmCountsOnce() {
        List<Rated> dupes = List.of(
                rated(5.0, "2000-01-01", List.of("Crime"), List.of("heist", "heist"), "X"),
                rated(3.0, "2000-01-01", List.of("Drama"), List.of("london"), "Y"));

        // mu = 4.0, heist: n=1, m=5.0 -> (1/5) * 1.0
        assertEquals(0.2, TasteProfile.build(dupes, 4).affinity(Namespace.KEYWORD, "heist"), EPS);
    }

    private static Rated voted(double stars, double tmdb, List<String> keywords) {
        return new Rated(new FilmDetails(0, "2000-01-01", tmdb,
                List.of(), keywords, List.of()), stars);
    }

    private static FilmDetails withVote(double tmdb) {
        return new FilmDetails(0, "2000-01-01", tmdb, List.of(), List.of(), List.of());
    }

    // Least squares through (6,3) (8,4) (10,5): rating = 0 + 0.5 * tmdb
    @Test
    void baselineMapsCrowdRatingOntoYourScale() {
        TasteProfile p = TasteProfile.build(List.of(
                voted(3.0, 6.0, List.of()), voted(4.0, 8.0, List.of()), voted(5.0, 10.0, List.of())), 4);

        assertEquals(3.5, p.baseline(withVote(7.0)), EPS);
    }

    /*
        Fit: x=[6,6,8,8], y=[3,4,4,5] -> rating = 0.5 + 0.5 * tmdb
        Residuals: -0.5, +0.5, -0.5, +0.5
        "x" is on both -0.5 films: n=2 -> (2/6) * -0.5
     */
    @Test
    void affinityIsShrunkResidualAgainstTheCrowd() {
        TasteProfile p = TasteProfile.build(List.of(
                voted(3.0, 6.0, List.of("x")), voted(4.0, 6.0, List.of()),
                voted(4.0, 8.0, List.of("x")), voted(5.0, 8.0, List.of())), 4);

        assertEquals(-1.0 / 6, p.affinity(Namespace.KEYWORD, "x"), EPS);
    }

    // A film nobody on TMDB has rated can't use the crowd line
    @Test
    void filmWithNoVotesFallsBackToMu() {
        TasteProfile p = TasteProfile.build(List.of(
                voted(3.0, 6.0, List.of()), voted(4.0, 8.0, List.of()), voted(5.0, 10.0, List.of())), 4);

        assertEquals(4.0, p.baseline(withVote(0.0)), EPS);
    }

    // n films alternating between two (tmdb, stars) points
    private static List<Rated> alternating(int n, double loTmdb, double loStars,
                                           double hiTmdb, double hiStars) {
        List<Rated> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            out.add(i % 2 == 0 ? voted(loStars, loTmdb, List.of()) : voted(hiStars, hiTmdb, List.of()));
        }
        return out;
    }

    // No ratings at all: the only thing left to rank by is the crowd, tmdb / 2
    @Test
    void noRatingsRankByTheCrowd() {
        assertEquals(4.0, TasteProfile.build(List.of(), 4).baseline(withVote(8.0)), EPS);
    }

    // Two points would fit slope 2; too few to trust, so slope 0.5 through the mean (7, 3)
    @Test
    void fewRatingsUseThePriorSlopeThroughTheUsersMean() {
        TasteProfile p = TasteProfile.build(alternating(2, 6.0, 1.0, 8.0, 5.0), 4);

        assertEquals(4.0, p.baseline(withVote(9.0)), EPS);
    }

    // Same pattern with enough films: the fitted slope 2 is trusted
    @Test
    void enoughRatingsFitTheSlope() {
        TasteProfile p = TasteProfile.build(
                alternating(TasteProfile.MIN_VOTED, 6.0, 1.0, 8.0, 5.0), 4);

        assertEquals(7.0, p.baseline(withVote(9.0)), EPS);
    }

    // Every film rated the same by TMDB: no slope to fit, so the prior slope through the mean
    @Test
    void flatCrowdRatingsUseThePriorSlope() {
        assertEquals(5.0, TasteProfile.build(TRAINING, 4).baseline(withVote(9.0)), EPS);

        // Above the threshold too, where least squares would divide by zero
        List<Rated> flat = new ArrayList<>();
        for (int i = 0; i < TasteProfile.MIN_VOTED; i++) flat.add(voted(4.0, 7.0, List.of()));
        assertEquals(5.0, TasteProfile.build(flat, 4).baseline(withVote(9.0)), EPS);
    }

    @Test
    void countsRatedFilmsAndFilmsPerTag() {
        TasteProfile p = TasteProfile.build(TRAINING, 4);

        assertEquals(3, p.rated());
        assertEquals(2, p.count(Namespace.KEYWORD, "london"));
        assertEquals(1, p.count(Namespace.DIRECTOR, "X"));
        assertEquals(0, p.count(Namespace.KEYWORD, "hitman"));
    }

    // Taste panel: strongest tags each way, flukes from one or two films left out
    @Test
    void strongestTagsNeedEnoughFilms() {
        List<Rated> training = new ArrayList<>();
        for (int i = 0; i < 3; i++) training.add(rated(5.0, "2000-01-01", List.of("Crime"), List.of("heist"), "X"));
        for (int i = 0; i < 3; i++) training.add(rated(2.0, "2000-01-01", List.of("Drama"), List.of("musical"), "Y"));
        training.add(rated(5.0, "2000-01-01", List.of("Crime"), List.of("one-off"), "Z"));
        TasteProfile p = TasteProfile.build(training, 4);
        List<Namespace> shown = List.of(Namespace.GENRE, Namespace.KEYWORD);

        List<TagAffinity> higher = p.strongest(shown, 3, 5, true);
        List<TagAffinity> lower = p.strongest(shown, 3, 5, false);

        assertEquals(List.of("Crime", "heist"), higher.stream().map(TagAffinity::tag).sorted().toList());
        assertEquals(List.of("Drama", "musical"), lower.stream().map(TagAffinity::tag).sorted().toList());
        assertTrue(higher.get(0).value() >= higher.get(1).value());
        assertTrue(lower.get(0).value() <= lower.get(1).value());
        assertEquals(1, p.strongest(shown, 3, 1, true).size());
    }
}
