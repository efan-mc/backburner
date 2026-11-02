package com.efang;

import java.util.List;
import java.util.OptionalInt;

public record FilmDetails(int tmdbId, String releaseDate, List<String> genres, List<String> keywords, List<String> directors) {
    public OptionalInt releaseYear() {
        if (releaseDate == null || releaseDate.length() < 4) {
            return OptionalInt.empty();
        }
        try {
            return OptionalInt.of(Integer.parseInt(releaseDate.substring(0, 4)));
        } catch (NumberFormatException e) {
            return OptionalInt.empty();
        }
    }
}
