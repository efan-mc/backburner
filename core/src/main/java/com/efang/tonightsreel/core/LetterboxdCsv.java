package com.efang.tonightsreel.core;

import java.io.IOException;
import java.io.Reader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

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

    // Ratings export has the same columns plus a star rating
    private static final List<String> RATINGS_REQUIRED =
            List.of("Date", "Name", "Year", "Letterboxd URI", "Rating");

    // Caps error text, a bad header or cell could be huge
    static final int MAX_MESSAGE_LENGTH = 200;

    public record ParseResult<T>(List<T> entries, List<String> skipped) {
        public ParseResult {
            entries = List.copyOf(entries);
            skipped = List.copyOf(skipped);
        }

        public int skippedCount() {
            return skipped.size();
        }
    }

    public static ParseResult<LetterboxdFilm> parse(Reader reader) throws IOException {
        return parse(reader, Integer.MAX_VALUE);
    }

    public static ParseResult<RatedFilm> parseRatings(Reader reader) throws IOException {
        return parseRatings(reader, Integer.MAX_VALUE);
    }

    // Stops once past maxRows
    public static ParseResult<LetterboxdFilm> parse(Reader reader, int maxRows) throws IOException {
        return parseRows(reader, REQUIRED, maxRows, LetterboxdCsv::film);
    }

    public static ParseResult<RatedFilm> parseRatings(Reader reader, int maxRows) throws IOException {
        return parseRows(reader, RATINGS_REQUIRED, maxRows,
                r -> new RatedFilm(film(r), Double.parseDouble(r.get("Rating"))));
    }

    public static ParseResult<LetterboxdFilm> parse(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path)) {
            return parse(reader);
        }
    }

    public static ParseResult<RatedFilm> parseRatings(Path path) throws IOException {
        try (Reader reader = Files.newBufferedReader(path)) {
            return parseRatings(reader);
        }
    }

    // Shared by both files: header check, then one T per row, bad rows skipped
    private static <T> ParseResult<T> parseRows(Reader reader, List<String> required, int maxRows,
                                                Function<CSVRecord, T> toRow)
            throws IOException {
        List<T> entries = new ArrayList<>();
        List<String> skipped = new ArrayList<>();

        try (CSVParser parser = FORMAT.parse(reader)) {
            // Rejects the wrong kind of file
            List<String> headers = parser.getHeaderNames();
            List<String> missing = required.stream()
                    .filter(h -> !headers.contains(h))
                    .toList();

            if (!missing.isEmpty()) {
                throw new IllegalArgumentException(
                        "Not the expected Letterboxd CSV — missing column(s): " + missing
                                + ". Found: " + headers);
            }

            // Parses CSV, catches skipped and adds to skipped list
            for (CSVRecord record : parser) {
                if (record.getRecordNumber() > maxRows) {
                    throw new IllegalArgumentException("more than " + maxRows + " rows");
                }
                try {
                    entries.add(toRow.apply(record));
                } catch (RuntimeException e) {
                    skipped.add(clip("row " + record.getRecordNumber()
                            + ": " + e.getMessage()));
                }
            }
        }

        return new ParseResult<>(entries, skipped);
    }

    static String clip(String message) {
        return message.length() <= MAX_MESSAGE_LENGTH
                ? message
                : message.substring(0, MAX_MESSAGE_LENGTH - 1) + "…";
    }

    // The four columns every Letterboxd film export shares
    private static LetterboxdFilm film(CSVRecord r) {
        return new LetterboxdFilm(
                r.get("Name"),
                Integer.parseInt(r.get("Year")),
                LocalDate.parse(r.get("Date")),
                r.get("Letterboxd URI"));
    }
}
