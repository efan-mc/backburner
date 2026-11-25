package com.efang.tonightsreel.dto;

import java.time.LocalDate;
import java.util.List;
/*
    The values held on the card in the front end
 */
public record CardResponse(int tmdbId, String title, Integer year, Integer runtimeMinutes, String director,
                           List<String> cast, String tagline, String overview, List<String> genres,
                           String posterPath, String backdropPath, double tmdbRating,
                           double crowd, double taste, double predicted,
                           List<NamespaceResponse> namespaces, List<String> topTags, LocalDate dateAdded,
                           List<RatedFilmResponse> becauseYouRated) {

    public record NamespaceResponse(String namespace, double value, List<TagResponse> tags) {}

    public record TagResponse(String tag, double value) {}

    // A film you rated that shares this one's strongest tags, for the card back
    public record RatedFilmResponse(String title, Integer year, double rating, List<String> tags) {}
}