package com.efang;

import java.io.IOException;
import java.io.Reader;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

public class WatchlistCsv {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .build();

    public record ParseResult(List<WatchlistEntry> entries, List<String> skipped) {
        public int skippedCount() {
            return skipped.size();
        }
    }

    public static ParseResult parse(Reader reader) throws IOException {
        List<WatchlistEntry> entries = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        try (CSVParser parser = FORMAT.parse(reader)) {
            for (CSVRecord record : parser) {
                entries.add(new WatchlistEntry(
                        record.get("Name"),
                        Integer.parseInt(record.get("Year")),
                        LocalDate.parse(record.get("Date")),
                        record.get("Letterboxd URI")
                ));
            }
        }

        return new ParseResult(entries, skipped);
    }

}
