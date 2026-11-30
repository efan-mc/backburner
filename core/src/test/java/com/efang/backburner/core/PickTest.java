package com.efang.backburner.core;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class PickTest {

    private static final double EPS = 1e-9;

    private static FilmDetails film(List<String> genres, List<String> keywords, String director) {
        return new FilmDetails(0, "2000-01-01", 7.0, genres, keywords, List.of(director));
    }

    // mu = 4.0, all tmdb 7.0 so the crowd line is flat at mu
    // heist 1/6, london -1/6, Crime 1/6, Drama -0.2, X 1/6, Y -1/6
    private static final TasteProfile PROFILE = TasteProfile.build(List.of(
            new Rated(film(List.of("Crime"), List.of("heist"), "X"), 5.0),
            new Rated(film(List.of("Crime"), List.of("heist", "london"), "Y"), 4.0),
            new Rated(new FilmDetails(0, "1975-01-01", 7.0, List.of("Drama"), List.of("london"), List.of("Y")), 3.0)), 4);

    private static final Weights W = new Weights(0.3, 0.4, 0.0, 0.3, 4.0);

    private static Pick pick(FilmDetails f) {
        return Pick.of(new WatchlistEntry(f, LocalDate.of(2024, 1, 1)), PROFILE, W);
    }

    @Test
    void predictedMatchesTheScorer() {
        FilmDetails f = film(List.of("Crime", "Drama"), List.of("heist", "london"), "X");

        Pick p = pick(f);

        assertEquals(Scorer.predict(f, PROFILE, W), p.predicted(), EPS);
        assertEquals(PROFILE.baseline(f), p.crowd(), EPS);
        assertEquals(p.predicted() - p.crowd(), p.taste(), EPS);
    }

    // The bars on the card back add up to the taste number on the front
    @Test
    void namespaceValuesSumToTaste() {
        Pick p = pick(film(List.of("Crime", "Drama"), List.of("heist", "london"), "X"));

        double sum = p.namespaces().stream().mapToDouble(NamespaceWhy::value).sum();
        assertEquals(p.taste(), sum, EPS);
    }

    // Decade has weight 0 so it gets no bar
    @Test
    void zeroWeightNamespacesAreLeftOut() {
        Pick p = pick(film(List.of("Crime"), List.of("heist"), "X"));

        assertEquals(List.of(Namespace.GENRE, Namespace.KEYWORD, Namespace.DIRECTOR),
                p.namespaces().stream().map(NamespaceWhy::namespace).toList());
    }

    // keyword: 4 * 0.4 * avg(1/6, -1/6) = 0, tags keep their raw a(t)
    @Test
    void namespaceValueIsScaledAndTagsAreRaw() {
        Pick p = pick(film(List.of("Crime"), List.of("heist", "london"), "X"));

        NamespaceWhy keyword = p.namespaces().get(1);
        assertEquals(0.0, keyword.value(), EPS);
        assertEquals(1.0 / 6, keyword.tags().get(0).value(), EPS);
        NamespaceWhy genre = p.namespaces().get(0);
        assertEquals(4 * 0.3 / 6, genre.value(), EPS);
    }

    @Test
    void atMostThreeTagsPerNamespaceStrongestFirst() {
        FilmDetails f = film(List.of(), List.of("unseen", "heist", "london", "other"), "X");

        List<TagAffinity> tags = pick(f).namespaces().get(1).tags();

        assertEquals(3, tags.size());
        assertEquals(1.0 / 6, Math.abs(tags.get(0).value()), EPS);
        assertEquals(1.0 / 6, Math.abs(tags.get(1).value()), EPS);
        assertEquals(0.0, tags.get(2).value(), EPS);
    }

    // Front tags: positive only, by what they add to this film's score
    // X adds 4 * 0.3 * 1/6 = 0.2 alone, heist shares its namespace with london so adds 4 * 0.4 * 1/6 / 2
    @Test
    void topTagsArePositiveContributionsLargestFirst() {
        Pick p = pick(film(List.of("Drama"), List.of("heist", "london"), "X"));

        assertEquals(List.of("X", "heist"), p.topTags());
    }

    @Test
    void noTagsNoBars() {
        Pick p = pick(new FilmDetails(0, null, 7.0, List.of(), List.of(), List.of()));

        assertEquals(0.0, p.taste(), EPS);
        assertEquals(List.of(), p.topTags());
        p.namespaces().forEach(ns -> assertEquals(List.of(), ns.tags()));
    }

    // Under 20 rated films the crowd line is the prior 0.5 + tmdb / 2.
    // Crime, heist and X add 0.2 + 0.267 + 0.2 = 0.667 taste, so tmdb 8.6 scores 4.8 + 0.667 = 5.47
    private static FilmDetails liked(double tmdb) {
        return new FilmDetails(0, "2000-01-01", tmdb, List.of("Crime"), List.of("heist"), List.of("X"));
    }

    @Test
    void cardIsCappedAtFiveStars() {
        Pick p = pick(liked(8.6));

        Pick card = p.onStarScale();

        assertTrue(p.predicted() > 5);
        assertEquals(5.0, card.predicted(), EPS);
        assertEquals(4.8, card.crowd(), EPS);
        assertEquals(0.2, card.taste(), EPS);
    }

    // The cap takes the excess off taste, so the sum and the bars on the card still add up
    @Test
    void cappedCardStillAddsUp() {
        Pick card = pick(liked(8.6)).onStarScale();

        double sum = card.namespaces().stream().mapToDouble(NamespaceWhy::value).sum();
        assertEquals(card.predicted() - card.crowd(), card.taste(), EPS);
        assertEquals(card.taste(), sum, EPS);
    }

    // tmdb 10 puts the crowd line itself at 5.5
    @Test
    void crowdPastFiveIsCappedToo() {
        Pick card = pick(liked(10.0)).onStarScale();

        assertEquals(5.0, card.crowd(), EPS);
        assertEquals(5.0, card.predicted(), EPS);
        assertEquals(0.0, card.taste(), EPS);
    }

    // tmdb 0.2 -> crowd 0.6, and Drama, london and Y take 0.707 off -> below half a star
    @Test
    void cardNeverGoesBelowHalfAStar() {
        Pick card = pick(new FilmDetails(0, "2000-01-01", 0.2, List.of("Drama"), List.of("london"), List.of("Y")))
                .onStarScale();

        assertEquals(0.5, card.predicted(), EPS);
        assertEquals(0.6, card.crowd(), EPS);
        assertEquals(-0.1, card.taste(), EPS);
    }

    @Test
    void onTheScaleNothingChanges() {
        Pick p = pick(film(List.of("Crime", "Drama"), List.of("heist", "london"), "X"));

        assertSame(p, p.onStarScale());
    }
}
