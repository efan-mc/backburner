package com.efang.backburner.core;

import java.time.LocalDate;

// A matched watchlist film that the member hasn't watched yet
public record WatchlistEntry(FilmDetails film, LocalDate dateAdded) {
}
