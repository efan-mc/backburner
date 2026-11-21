package com.efang.tonightsreel.core;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class TitleMatcher {
    public static MatchResult match(LetterboxdFilm entry, List<Candidate>
                                    candidates) {
        List<Candidate> exact = new ArrayList<>();
        List<Candidate> offByOne = new ArrayList<>();

        for (Candidate c : candidates) {
            if (!titlesEqual(c.title(), entry.name())) {
                continue;
            }
            int gap = Math.abs(c.releaseYear().orElse(-1) - entry.year());
            if (gap == 0) {
                exact.add(c);
            } else if (gap == 1) {
                offByOne.add(c);
            }
        }

        // Rules for different matching levels
        if (!exact.isEmpty()) {
            return best(entry, exact, MatchRule.EXACT);
        }
        if (!offByOne.isEmpty()) {
            return best(entry, offByOne, MatchRule.YEAR_OFF_BY_ONE);
        }
        return new MatchResult(entry, null, MatchRule.FAILED, false, List.of());
    }

    private static boolean titlesEqual(String a, String b) {
        return TitleNormaliser.normalise(a).equals(TitleNormaliser.normalise(b));
    }

    // Logic if there is multiple matches choose higher score
    private static MatchResult best(LetterboxdFilm entry, List<Candidate> hits,
                                    MatchRule rule) {
        Candidate pick = hits.stream()
                .max(Comparator.comparingInt(Candidate::voteCount))
                .orElseThrow();
        return new MatchResult(entry, pick, rule, hits.size() > 1, List.of());
    }
}
