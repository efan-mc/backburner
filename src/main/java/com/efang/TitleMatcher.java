package com.efang;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class TitleMatcher {
    public static MatchResult match(WatchlistEntry entry, List<Candidate>
                                    candidates) {
        List<Candidate> exact = new ArrayList<>();
        for (Candidate c : candidates) {
            if (titlesEqual(c.title(), entry.name())
                && c.releaseYear().orElse(-1) == entry.year()) {
                exact.add(c);
            }
        }

        // Logic if there is multiple matches choose higher score
        if (!exact.isEmpty()) {
            Candidate pick = exact.stream()
                    .max(Comparator.comparingInt(Candidate::voteCount))
                    .orElseThrow();
            return new MatchResult(entry, pick, MatchRule.EXACT,
                    exact.size() > 1, List.of());
        }
        return null;
    }

    private static boolean titlesEqual(String a, String b) {
        return TitleNormaliser.normalise(a).equals(TitleNormaliser.normalise(b));
    }
}
