package com.efang.tonightsreel.core;

import java.util.Comparator;
import java.util.List;

public enum Mode {
    TONIGHT, // Whole watchlist
    BACKLOG; // Only oldest added films

    public List<WatchlistEntry> pool(List<WatchlistEntry> watchlist) {
        if (this == TONIGHT) return watchlist;

        int quarter = (watchlist.size() + 3) / 4;
        return watchlist.stream()
                .sorted(Comparator.comparing(WatchlistEntry::dateAdded))
                .limit(quarter)
                .toList();
    }
}
