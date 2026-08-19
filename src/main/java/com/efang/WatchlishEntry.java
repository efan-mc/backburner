package com.efang;

import java.time.LocalDate;

public record WatchlishEntry(String name, int year, LocalDate dateAdded, String uri) {

}
