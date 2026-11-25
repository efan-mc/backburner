package com.efang.tonightsreel.dto;

import java.util.List;

// The panels under the picks: counts, taste against the audience, and what couldn't be matched
public record ProfileResponse(int watchlist, int rated, int matched,
                              List<TasteTag> higher, List<TasteTag> lower, List<UnmatchedFilm> unmatched) {

    public record TasteTag(String namespace, String tag, double value) {}

    public record UnmatchedFilm(String title, int year) {}
}
