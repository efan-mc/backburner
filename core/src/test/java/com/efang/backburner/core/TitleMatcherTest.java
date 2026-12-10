package com.efang.backburner.core;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
public class TitleMatcherTest {

    // Testing Objects
    private static LetterboxdFilm entry(String name, int year) {
        return new LetterboxdFilm(name, year,
                LocalDate.of(2024, 10, 22), "https://boxd.it/x");
    }

    private static Candidate candidate(int id, String title, String date,
                                       int votes){
        return new Candidate(id, title, title, date, votes, 1.0);
    }

    // Checks MatchRule
    @Test
    void exactTitleAndYearMatches() {
        var result = TitleMatcher.match(
                entry("Snatch", 2000),
                List.of(candidate(107, "Snatch", "2000-09-01", 10307)));

        assertEquals(MatchRule.EXACT, result.rule());
        assertEquals(107, result.pick().tmdbId());
        assertTrue(result.confident());
    }

    @Test
    void sameTitleYearPicksHigestScoredMatch() {
        var result = TitleMatcher.match(
                entry("Crash", 2004),
                List.of(candidate(1, "Crash", "2004-05-06", 40),
                        candidate(2, "Crash", "2004-09-10", 4500)));
        assertEquals(2, result.pick().tmdbId());
        assertTrue(result.tiebroken());
        assertFalse(result.confident());
    }

    @Test
    void noMatchingCandidates() {
        var result = TitleMatcher.match(
                entry("Snatch", 2000),
                List.of(candidate(949, "Heat", "1995-12-15", 9000))
        );

        assertNotNull(result);
        assertEquals(MatchRule.FAILED, result.rule());
        assertNull(result.pick());
        assertFalse(result.confident());
    }

    @Test
    void yearOffByOneStillMatches() {
        var result = TitleMatcher.match(
                entry("Snatch", 2000),
                List.of(candidate(107, "Snatch", "2001-01-19", 10307)));

        assertEquals(MatchRule.YEAR_OFF_BY_ONE, result.rule());
        assertEquals(107, result.pick().tmdbId());
        assertTrue(result.confident());
    }

    @Test
    void yearOffByTwoDoesNotMatch() {
        var result = TitleMatcher.match(
                entry("Snatch", 2000),
                List.of(candidate(107, "Snatch", "2002-01-19", 10307)));

        assertEquals(MatchRule.FAILED, result.rule());
    }

    // Non-Latin titles must compare on their own letters, not collapse to ""
    @Test
    void differentNonLatinTitlesDoNotMatch() {
        var result = TitleMatcher.match(
                entry("七人の侍", 1954),
                List.of(candidate(18148, "東京物語", "1953-11-03", 1200)));

        assertEquals(MatchRule.FAILED, result.rule());
    }

    @Test
    void sameNonLatinTitleMatches() {
        var result = TitleMatcher.match(
                entry("七人の侍", 1954),
                List.of(candidate(18148, "東京物語", "1954-01-01", 1200),
                        candidate(346, "七人の侍", "1954-04-26", 4000)));

        assertEquals(MatchRule.EXACT, result.rule());
        assertEquals(346, result.pick().tmdbId());
    }

    @Test
    void punctuationOnlyTitlesNeverMatch() {
        var result = TitleMatcher.match(
                entry("...", 2010),
                List.of(candidate(1, "!!!", "2010-01-01", 10)));

        assertEquals(MatchRule.FAILED, result.rule());
    }
}
