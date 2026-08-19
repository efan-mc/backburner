package com.efang;

import java.time.LocalDate;

public record WatchlistEntry(String name, int year, LocalDate dateAdded, String uri) {

}
