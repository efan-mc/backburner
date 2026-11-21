package com.efang.tonightsreel.core;

import java.util.OptionalInt;

// TMDB gives release_date as "YYYY-MM-DD", or empty/null for unreleased films
final class ReleaseDate {

    private ReleaseDate() {}

    static OptionalInt year(String releaseDate) {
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
