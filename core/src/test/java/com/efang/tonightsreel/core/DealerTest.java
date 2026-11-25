package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class DealerTest {

    // No ratings: predicted is tmdb / 2, so each film's score is set by its vote average
    private static final TasteProfile CROWD_ONLY = TasteProfile.build(List.of(), 4);
    private static final Weights W = Weights.SHIPPED;

    private static WatchlistEntry film(int id, double voteAverage) {
        return new WatchlistEntry(new FilmDetails(id, "2000-01-01", voteAverage, List.of(), List.of(), List.of()),
                LocalDate.of(2024, 1, 1));
    }

    // ids 1..n, id 1 best, each 0.1 stars below the last
    private static List<WatchlistEntry> ladder(int n) {
        List<WatchlistEntry> pool = new ArrayList<>();
        for (int i = 1; i <= n; i++) pool.add(film(i, 9.0 - 0.2 * (i - 1)));
        return pool;
    }

    private static TasteProfile rated() {
        List<Rated> training = new ArrayList<>();
        for (int i = 0; i < 30; i++) {
            training.add(new Rated(new FilmDetails(i, "2000-01-01", 5 + i % 5, List.of(), List.of(), List.of()), 1 + i % 5));
        }
        return TasteProfile.build(training, 4);
    }

    private static List<Integer> ids(Picks picks) {
        return picks.cards().stream().map(p -> p.entry().film().tmdbId()).toList();
    }

    @Test
    void dealsEightDistinctFilms() {
        Picks picks = Dealer.deal(ladder(40), CROWD_ONLY, W, Set.of(), null, new Random(1));

        assertEquals(8, picks.cards().size());
        assertEquals(8, new HashSet<>(ids(picks)).size());
    }

    @Test
    void smallPoolDealsWhatThereIs() {
        assertEquals(3, Dealer.deal(ladder(3), CROWD_ONLY, W, Set.of(), null, new Random(1)).cards().size());
        assertEquals(List.of(), Dealer.deal(List.of(), CROWD_ONLY, W, Set.of(), null, new Random(1)).cards());
    }

    // Only the top 24 are ever candidates, however lucky the draw
    @Test
    void onlyTheTopCandidatesAreDealt() {
        for (int seed = 0; seed < 200; seed++) {
            for (int id : ids(Dealer.deal(ladder(40), CROWD_ONLY, W, Set.of(), null, new Random(seed)))) {
                assertTrue(id <= Dealer.CANDIDATES, "dealt " + id);
            }
        }
    }

    // Excluding the top film lets the 25th in
    @Test
    void excludedFilmsAreNeverDealtAndFreeTheirSlot() {
        Set<Integer> excluded = Set.of(1, 2, 3);
        boolean sawTwentyFifth = false;
        for (int seed = 0; seed < 300; seed++) {
            List<Integer> dealt = ids(Dealer.deal(ladder(40), CROWD_ONLY, W, excluded, null, new Random(seed)));
            assertTrue(dealt.stream().noneMatch(excluded::contains));
            assertTrue(dealt.stream().allMatch(id -> id <= Dealer.CANDIDATES + 3));
            sawTwentyFifth |= dealt.contains(25);
        }
        assertTrue(sawTwentyFifth);
    }

    @Test
    void sameSeedSamePicks() {
        assertEquals(ids(Dealer.deal(ladder(40), CROWD_ONLY, W, Set.of(), null, new Random(42))),
                ids(Dealer.deal(ladder(40), CROWD_ONLY, W, Set.of(), null, new Random(42))));
    }

    // Two films 0.3 stars apart: the better one leads with p = 1 / (1 + e^-1) = 0.731
    @Test
    void softmaxOddsMatchTheTemperature() {
        List<WatchlistEntry> pair = List.of(film(1, 7.6), film(2, 7.0));
        Random random = new Random(7);
        int firstWins = 0, trials = 20_000;
        for (int i = 0; i < trials; i++) {
            if (ids(Dealer.deal(pair, CROWD_ONLY, W, Set.of(), null, random)).get(0) == 1) firstWins++;
        }

        assertEquals(1 / (1 + Math.exp(-1)), (double) firstWins / trials, 0.015);
    }

    // A shared pick goes first, counts as one of the 8 and isn't dealt twice
    // Pins the 2nd best, which the draw would pick most of the time if it were still in it
    @Test
    void pinnedFilmComesFirst() {
        for (int seed = 0; seed < 50; seed++) {
            List<Integer> dealt = ids(Dealer.deal(ladder(40), CROWD_ONLY, W, Set.of(), 2, new Random(seed)));
            assertEquals(2, dealt.get(0));
            assertEquals(8, dealt.size());
            assertEquals(1, dealt.stream().filter(id -> id == 2).count());
        }
    }

    // A pinned film outside the top 24 still leads, one that isn't in the pool is ignored
    @Test
    void pinnedFilmFromAnywhereInThePool() {
        assertEquals(40, ids(Dealer.deal(ladder(40), CROWD_ONLY, W, Set.of(), 40, new Random(1))).get(0));
        assertEquals(8, Dealer.deal(ladder(40), CROWD_ONLY, W, Set.of(), 999, new Random(1)).cards().size());
    }

    @Test
    void noRatingsIsColdStart() {
        assertEquals(Signal.COLD_START, Dealer.deal(ladder(10), CROWD_ONLY, W, Set.of(), null, new Random(1)).signal());
    }

    @Test
    void spreadUnderAQuarterStarIsLowSignal() {
        List<WatchlistEntry> flat = List.of(film(1, 7.0), film(2, 7.1), film(3, 7.2));

        assertEquals(Signal.LOW_SIGNAL, Dealer.deal(flat, rated(), W, Set.of(), null, new Random(1)).signal());
    }

    @Test
    void enoughSpreadIsNormal() {
        assertEquals(Signal.NORMAL, Dealer.deal(ladder(10), rated(), W, Set.of(), null, new Random(1)).signal());
    }

    // Spread is measured before excludes, so passing on films can't flip the message
    @Test
    void signalIgnoresExcludes() {
        List<WatchlistEntry> pool = List.of(film(1, 9.0), film(2, 7.0), film(3, 7.1));

        assertEquals(Signal.NORMAL, Dealer.deal(pool, rated(), W, Set.of(1), null, new Random(1)).signal());
    }
}
