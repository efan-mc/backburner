package com.efang;

import java.util.OptionalInt;

import com.fasterxml.jackson.annotation.JsonProperty;

public record Candidate(
        @JsonProperty("id") int tmdbId,
        @JsonProperty("title") String title,
        @JsonProperty("original_title") String originalTitle,
        @JsonProperty("release_date") String releaseDate,
        @JsonProperty("vote_count") int voteCount,
        @JsonProperty("popularity") double popularity) {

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
