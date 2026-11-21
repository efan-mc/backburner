package com.efang.tonightsreel.core;

import java.util.List;

public record MatchResult(
        LetterboxdFilm entry,
        Candidate pick,
        MatchRule rule,
        boolean tiebroken,
        List<Candidate> alternatives
) {

    public MatchResult {
        alternatives = List.copyOf(alternatives);
    }

    // Only counts complete matches
    public boolean confident() {
        return pick != null && !tiebroken;
    }
}
