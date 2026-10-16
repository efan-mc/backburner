package com.efang;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVRecord;

public class LetterboxdCsv {

    private static final CSVFormat FORMAT = CSVFormat.DEFAULT.builder()
            .setHeader()
            .setSkipHeaderRecord(true)
            .setIgnoreEmptyLines(true)
            .setTrim(true)
            .build();

    private static final List<String> REQUIRED =
            List.of("Date", "Name", "Year", "Letterboxd URI");

    public record ParseResult(List<LetterboxdFilm> entries, List<String> skipped) {
        public ParseResult {
            entries = List.copyOf(entries);
            skipped = List.copyOf(skipped);
        }

        public int skippedCount() {
            return skipped.size();
        }
    }

    public static ParseResult parse(Reader reader) throws IOException {
        List<LetterboxdFilm> entries = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        try (CSVParser parser = FORMAT.parse(reader)) {
            // Rejects non-watchlist file
            List<String> headers = parser.getHeaderNames();
            List<String> missing = REQUIRED.stream()
                    .filter(h -> !headers.contains(h))
                    .toList();

            if (!missing.isEmpty()) {
                throw new IllegalArgumentException(
                        "Not a Letterboxd watchlist.csv — missing column(s): " + missing
                                + ". Found: " + headers);
            }

            // Parses CSV, catches skipped and adds to skipped list
            for (CSVRecord record : parser) {
                try {
                    entries.add(new LetterboxdFilm(
                            record.get("Name"),
                            Integer.parseInt(record.get("Year")),
                            LocalDate.parse(record.get("Date")),
                            record.get("Letterboxd URI")
                    ));
                } catch (RuntimeException e) {
                    skipped.add("row " + record.getRecordNumber()
                            + ": " + e.getMessage());
                }
            }
        }

        return new ParseResult(entries, skipped);
    }

    public static ParseResult parse(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path)) {
            return parse(reader);
        }
    }

}
