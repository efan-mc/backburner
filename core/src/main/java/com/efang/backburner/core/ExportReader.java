package com.efang.backburner.core;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipException;
import java.util.zip.ZipInputStream;

/*
    Reads a Letterboxd export zip in memory.
    Only the three root CSVs are kept, matched by exact path
 */
public final class ExportReader {

    public static final long MAX_UNCOMPRESSED_BYTES = 200L * 1024 * 1024;
    // One file per custom list, so this has to allow for heavy list makers
    public static final int MAX_ENTRIES = 2_000;

    // Real exports are well under these
    public static final int MAX_CSV_BYTES = 4 * 1024 * 1024;
    public static final int MAX_WATCHLIST_ROWS = 5_000;
    public static final int MAX_HISTORY_ROWS = 20_000;

    static final String NOT_A_ZIP =
            "That file isn't a zip. Upload the export exactly as Letterboxd sent it.";

    static final String NOT_AN_EXPORT = "This doesn't look like a Letterboxd export.";

    private static final String WATCHLIST = "watchlist.csv";
    private static final String RATINGS = "ratings.csv";
    private static final String WATCHED = "watched.csv";
    private static final Set<String> WANTED = Set.of(WATCHLIST, RATINGS, WATCHED);

    private ExportReader() {}

    public static Export read(InputStream in) throws IOException, InvalidExportException {
        return read(in, MAX_UNCOMPRESSED_BYTES);
    }

    // Budget is a parameter so tests can trip it without building a 200 MB zip
    static Export read(InputStream in, long budget) throws IOException, InvalidExportException {
        Map<String, byte[]> files = unzip(in, budget);

        if (!files.containsKey(WATCHLIST)) {
            throw new InvalidExportException("watchlist.csv is missing from the export.");
        }
        var watchlist = csv(WATCHLIST, files, r -> LetterboxdCsv.parse(r, MAX_WATCHLIST_ROWS));
        if (watchlist.entries().isEmpty()) {
            throw new InvalidExportException("watchlist.csv has no films.");
        }

        var ratings = files.containsKey(RATINGS)
                ? Optional.of(csv(RATINGS, files, r -> LetterboxdCsv.parseRatings(r, MAX_HISTORY_ROWS)))
                : Optional.<LetterboxdCsv.ParseResult<RatedFilm>>empty();
        var watched = files.containsKey(WATCHED)
                ? Optional.of(csv(WATCHED, files, r -> LetterboxdCsv.parse(r, MAX_HISTORY_ROWS)))
                : Optional.<LetterboxdCsv.ParseResult<LetterboxdFilm>>empty();

        return new Export(watchlist, ratings, watched);
    }

    private static Map<String, byte[]> unzip(InputStream in, long budget)
            throws IOException, InvalidExportException {
        Map<String, byte[]> kept = new HashMap<>();
        Set<String> seen = new HashSet<>();
        byte[] buffer = new byte[8192];
        long inflated = 0;
        int entries = 0;

        try (ZipInputStream zip = new ZipInputStream(in, StandardCharsets.UTF_8)) {
            ZipEntry entry;
            while ((entry = zip.getNextEntry()) != null) {
                String name = entry.getName();
                if (++entries > MAX_ENTRIES || isUnsafe(name) || !seen.add(name)) {
                    throw new InvalidExportException(NOT_AN_EXPORT);
                }

                // Count what actually comes out; the sizes in the entry header are written by the uploader
                ByteArrayOutputStream out = WANTED.contains(name) ? new ByteArrayOutputStream() : null;
                int n;
                while ((n = zip.read(buffer)) != -1) {
                    inflated += n;
                    if (inflated > budget) {
                        throw new InvalidExportException(NOT_AN_EXPORT);
                    }
                    if (out != null) {
                        out.write(buffer, 0, n);
                        if (out.size() > MAX_CSV_BYTES) {
                            throw new InvalidExportException(name + " is too large.");
                        }
                    }
                }
                if (out != null) kept.put(name, out.toByteArray());
            }
        } catch (ZipException e) {
            throw new InvalidExportException(NOT_A_ZIP);
        } catch (IllegalArgumentException e) {
            // Name isn't valid UTF-8
            throw new InvalidExportException(NOT_AN_EXPORT);
        }

        // Non-zip bytes don't throw
        if (entries == 0) throw new InvalidExportException(NOT_A_ZIP);
        return kept;
    }

    // Traversal and absolute paths never appear in a genuine export
    private static boolean isUnsafe(String name) {
        List<String> parts = List.of(name.split("/"));
        return name.startsWith("/") || name.contains("\\") || name.contains(":")
                || parts.contains("..") || parts.contains(".");
    }

    // LetterboxdCsv's parse methods, as something that can throw
    private interface Parser<T> {
        LetterboxdCsv.ParseResult<T> parse(Reader reader) throws IOException;
    }

    // Any failure to read a CSV is a problem with the upload, reported with the file's name
    private static <T> LetterboxdCsv.ParseResult<T> csv(String name, Map<String, byte[]> files, Parser<T> parser)
            throws InvalidExportException {
        try (Reader reader = new InputStreamReader(
                new ByteArrayInputStream(files.get(name)), StandardCharsets.UTF_8)) {
            return parser.parse(reader);
        } catch (IllegalArgumentException | IOException | UncheckedIOException e) {
            throw new InvalidExportException(LetterboxdCsv.clip(name + ": " + e.getMessage()));
        }
    }
}