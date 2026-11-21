package com.efang.tonightsreel.core;

import java.security.Key;
import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

// One exported film based on each of its labels
public record MemberFilm(String title, int year, LocalDate dateAdded, Double rating, boolean watched) {

    public boolean onWatchlist() {
        return dateAdded != null;
    }

    public static List<MemberFilm> fromExport(Export export) {
        Map<Key, MemberFilm> byKey = new LinkedHashMap<>();
        for (LetterboxdFilm f : export.watchlist().entries()) {
            add(byKey, new MemberFilm(f.name(), f.year(), f.dateAdded(), null, false));
        }
        export.ratings().ifPresent(ratings -> ratings.entries().forEach(r ->
                add(byKey, new MemberFilm(r.film().name(), r.film().year(), null, r.rating(), true))));
        export.watched().ifPresent(watched -> watched.entries().forEach(f ->
                add(byKey, new MemberFilm(f.name(), f.year(), null, null, true))));
        return List.copyOf(byKey.values());
    }

    private record Key(String title, int year) {}

    private static void add(Map<Key, MemberFilm> byKey, MemberFilm film) {
        byKey.merge(new Key(film.title, film.year), film, MemberFilm::combine);
    }

    private MemberFilm combine(MemberFilm other) {
        return new MemberFilm(title, year,
                dateAdded != null ? dateAdded : other.dateAdded,
                rating != null ? rating : other.rating,
                watched || other.watched);
    }
}
