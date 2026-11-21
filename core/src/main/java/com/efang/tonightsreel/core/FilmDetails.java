package com.efang.tonightsreel.core;

import java.util.List;
import java.util.OptionalInt;

public record FilmDetails(int tmdbId, String releaseDate, double voteAverage,
                          List<String> genres, List<String> keywords, List<String> directors) {
    public OptionalInt releaseYear() {
        return ReleaseDate.year(releaseDate);
    }

    // Tags for one namespace; decade is derived, e.g. 1999 -> "1990s"
    public List<String> tags(Namespace ns) {
        return switch (ns) {
            case GENRE -> genres;
            case KEYWORD -> keywords;
            case DIRECTOR -> directors;
            case DECADE -> {
                OptionalInt year = releaseYear();
                yield year.isPresent()
                        ? List.of((year.getAsInt() / 10 * 10) + "s")
                        : List.of();
            }
        };
    }
}
