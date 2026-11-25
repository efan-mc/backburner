package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class EvidenceTest {

    private static final Weights W = new Weights(0.3, 0.4, 0.0, 0.3, 4.0);

    private static FilmDetails film(int id, List<String> genres, List<String> keywords, String director) {
        return new FilmDetails(id, "2000-01-01", 7.0, genres, keywords, List.of(director));
    }

    // Audience line flat at 7.0
    private static final List<Rated> RATED = List.of(
            new Rated(film(1, List.of("Crime"), List.of("heist"), "Michael Mann"), 5.0),
            new Rated(film(2, List.of("Crime"), List.of("heist"), "Guy Ritchie"), 4.5),
            new Rated(film(3, List.of("Crime"), List.of(), "Michael Mann"), 4.0),
            new Rated(film(4, List.of("Musical"), List.of("singing"), "Someone"), 1.0),
            new Rated(film(5, List.of("Crime"), List.of("heist"), "Other"), 2.0));
    private static final TasteProfile PROFILE = TasteProfile.build(RATED, 4);

    private static List<Integer> ids(List<RatedEvidence> evidence) {
        return evidence.stream().map(RatedEvidence::tmdbId).toList();
    }

    // Shares Mann and heist with film 1, heist with 2, Mann with 3; strongest overlap first
    @Test
    void ratedFilmsSharingTheTagsThatLiftItStrongestFirst() {
        FilmDetails heat = film(99, List.of("Crime"), List.of("heist"), "Michael Mann");

        List<RatedEvidence> evidence = Evidence.becauseYouRated(heat, RATED, PROFILE, W, 3);

        assertEquals(1, evidence.get(0).tmdbId());
        assertEquals(5.0, evidence.get(0).rating());
        assertTrue(evidence.get(0).sharedTags().containsAll(List.of("Michael Mann", "heist")), evidence.toString());
        assertEquals(3, evidence.size());
    }

    // Films rated below your own average aren't evidence you'll like it, even if they share tags
    @Test
    void onlyFilmsRatedAboveYourAverage() {
        FilmDetails heat = film(99, List.of("Crime"), List.of("heist"), "Michael Mann");

        assertFalse(ids(Evidence.becauseYouRated(heat, RATED, PROFILE, W, 10)).contains(5));
    }

    // A tag you rate below the crowd can't be a reason to watch it
    @Test
    void sharedTagsMustBeOnesYouRateUp() {
        FilmDetails musical = film(98, List.of("Musical"), List.of("singing"), "Nobody");

        assertEquals(List.of(), Evidence.becauseYouRated(musical, RATED, PROFILE, W, 3));
    }

    // You loved one comedy but rate comedies down overall: sharing Comedy alone isn't a reason to watch
    @Test
    void aTagYouRateDownIsNoReasonEvenFromAFilmYouLoved() {
        List<Rated> rated = new ArrayList<>(RATED);
        rated.add(new Rated(film(10, List.of("Comedy"), List.of(), "A"), 4.5));
        rated.add(new Rated(film(11, List.of("Comedy"), List.of(), "B"), 1.0));
        rated.add(new Rated(film(12, List.of("Comedy"), List.of(), "C"), 1.0));
        TasteProfile p = TasteProfile.build(rated, 4);
        assertTrue(p.affinity(Namespace.GENRE, "Comedy") < 0);

        FilmDetails comedy = film(96, List.of("Comedy"), List.of(), "Nobody");

        assertEquals(List.of(), Evidence.becauseYouRated(comedy, rated, p, W, 3));
    }

    @Test
    void limitAndAtMostTwoTagsEach() {
        FilmDetails heat = film(99, List.of("Crime"), List.of("heist"), "Michael Mann");

        List<RatedEvidence> one = Evidence.becauseYouRated(heat, RATED, PROFILE, W, 1);

        assertEquals(1, one.size());
        assertTrue(one.get(0).sharedTags().size() <= 2);
    }

    @Test
    void zeroWeightNamespacesDontCount() {
        List<Rated> rated = new ArrayList<>(RATED);
        rated.add(new Rated(new FilmDetails(6, "2001-01-01", 7.0, List.of("Western"), List.of(), List.of("X")), 5.0));
        TasteProfile p = TasteProfile.build(rated, 4);
        FilmDetails sameDecade = new FilmDetails(97, "2003-01-01", 7.0, List.of("Documentary"), List.of(), List.of("Y"));

        assertEquals(List.of(), Evidence.becauseYouRated(sameDecade, rated, p, W, 3));
    }

    @Test
    void noRatingsNoEvidence() {
        assertEquals(List.of(), Evidence.becauseYouRated(film(1, List.of("Crime"), List.of(), "X"), List.of(),
                TasteProfile.build(List.of(), 4), W, 3));
    }
}