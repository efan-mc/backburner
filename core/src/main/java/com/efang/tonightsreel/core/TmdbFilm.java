package com.efang.tonightsreel.core;

import java.util.List;

// What the catalog stores for one film. topCast is the first few billed actors
public record TmdbFilm(FilmDetails details, String title, Integer runtimeMinutes, String posterPath,
                       String backdropPath, String overview, String tagline, List<String> topCast) {

    public TmdbFilm {
        topCast = topCast == null ? List.of() : List.copyOf(topCast);
    }
}