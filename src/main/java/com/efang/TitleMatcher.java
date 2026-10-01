package com.efang;

import java.util.List;

public class TitleMatcher {
    public static MatchResult match(WatchlistEntry entry, List<Candidate>
                                    candidates) {
        for (Candidate c : candidates) {
            if (titlesEqual(c.title(), entry.name())
                && c.releaseYear().orElse(-1) == entry.year()) {
                return new MatchResult(entry, c, MatchRule.EXACT,
                        false, List.of());
            }
        }
        return null;
    }

    private static boolean titlesEqual(String a, String b) {
        return TitleNormaliser.normalise(a).equals(TitleNormaliser.normalise(b));
    }
}
