package com.efang.tonightsreel.core;

import java.time.LocalDate;

// A matched watchlist film that the member hasn't watched yet
public record WatchlistEntry(FilmDetails film, LocalDate dateAdded) {
}
