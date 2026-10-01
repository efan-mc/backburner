package com.efang;

import java.util.List;

public record MatchResult(
        WatchlistEntry entry,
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
