package com.efang.tonightsreel.core;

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
        return ReleaseDate.year(releaseDate);
    }
}
