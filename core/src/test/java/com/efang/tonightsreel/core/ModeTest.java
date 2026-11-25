package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class ModeTest {

    private static WatchlistEntry added(int id, String date) {
        return new WatchlistEntry(new FilmDetails(id, "2000-01-01", 7.0, List.of(), List.of(), List.of()),
                LocalDate.parse(date));
    }

    private static List<Integer> ids(List<WatchlistEntry> entries) {
        return entries.stream().map(e -> e.film().tmdbId()).sorted().toList();
    }

    @Test
    void tonightIsTheWholeWatchlist() {
        List<WatchlistEntry> list = List.of(added(1, "2024-01-01"), added(2, "2020-01-01"));

        assertEquals(List.of(1, 2), ids(Mode.TONIGHT.pool(list)));
    }

    // 8 films -> the 2 added longest ago, whatever order they arrive in
    @Test
    void backlogIsTheOldestQuarter() {
        List<WatchlistEntry> list = new ArrayList<>();
        for (int i = 1; i <= 8; i++) list.add(added(i, (2026 - i) + "-01-01"));

        assertEquals(List.of(7, 8), ids(Mode.BACKLOG.pool(list)));
    }

    // 5 / 4 rounds up, so a short list still has a backlog
    @Test
    void backlogRoundsUp() {
        List<WatchlistEntry> list = new ArrayList<>();
        for (int i = 1; i <= 5; i++) list.add(added(i, (2026 - i) + "-01-01"));

        assertEquals(List.of(4, 5), ids(Mode.BACKLOG.pool(list)));
        assertEquals(1, Mode.BACKLOG.pool(List.of(added(1, "2024-01-01"))).size());
    }

    @Test
    void emptyWatchlistIsAnEmptyPool() {
        assertEquals(List.of(), Mode.BACKLOG.pool(List.of()));
        assertEquals(List.of(), Mode.TONIGHT.pool(List.of()));
    }
}
