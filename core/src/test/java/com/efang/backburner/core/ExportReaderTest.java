package com.efang.backburner.core;

import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class ExportReaderTest {

    private static final String WATCHLIST = """
            Date,Name,Year,Letterboxd URI
            2024-10-22,Suzume,2022,https://boxd.it/yv7Y
            2024-11-18,Snatch,2000,https://boxd.it/x1
            """;
    private static final String RATINGS = """
            Date,Name,Year,Letterboxd URI,Rating
            2024-10-21,The Godfather,1972,https://boxd.it/2aNK,4.5
            """;
    private static final String WATCHED = """
            Date,Name,Year,Letterboxd URI
            2024-10-21,The Godfather,1972,https://boxd.it/2aNK
            """;

    // Builds a zip in memory; insertion order is entry order
    private static byte[] zip(Map<String, String> files) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (var file : files.entrySet()) {
                zip.putNextEntry(new ZipEntry(file.getKey()));
                zip.write(file.getValue().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        }
        return bytes.toByteArray();
    }

    private static Export read(byte[] zip) throws Exception {
        return ExportReader.read(new ByteArrayInputStream(zip));
    }

    private static String rejection(byte[] zip) {
        return assertThrows(InvalidExportException.class, () -> read(zip)).getMessage();
    }

    @Test
    void readsTheThreeRootCsvs() throws Exception {
        Export export = read(zip(Map.of(
                "watchlist.csv", WATCHLIST, "ratings.csv", RATINGS, "watched.csv", WATCHED)));

        assertEquals(2, export.watchlist().entries().size());
        assertEquals(4.5, export.ratings().orElseThrow().entries().get(0).rating());
        assertEquals("The Godfather", export.watched().orElseThrow().entries().get(0).name());
    }

    // The real export has deleted/ and orphaned/ copies
    @Test
    void ignoresCopiesOutsideTheRoot() throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("watchlist.csv", WATCHLIST);
        // After the real one, so a basename match would overwrite it
        files.put("deleted/watchlist.csv", WATCHLIST + "2024-01-01,Deleted Film,1999,https://boxd.it/d\n");
        files.put("orphaned/ratings.csv", RATINGS);

        Export export = read(zip(files));

        assertEquals(2, export.watchlist().entries().size());
        assertTrue(export.ratings().isEmpty());
    }

    // A new Letterboxd user may have rated nothing; that's the cold-start path, not an error
    @Test
    void ratingsAndWatchedAreOptional() throws Exception {
        Export export = read(zip(Map.of("watchlist.csv", WATCHLIST)));

        assertTrue(export.ratings().isEmpty());
        assertTrue(export.watched().isEmpty());
    }

    @Test
    void missingWatchlistIsRejected() throws Exception {
        assertTrue(rejection(zip(Map.of("ratings.csv", RATINGS))).contains("watchlist.csv"));
    }

    @Test
    void emptyWatchlistIsRejected() throws Exception {
        String headerOnly = "Date,Name,Year,Letterboxd URI\n";

        assertTrue(rejection(zip(Map.of("watchlist.csv", headerOnly))).contains("no films"));
    }

    // A file with the right name but the wrong columns, e.g. a different Letterboxd CSV renamed
    @Test
    void wrongColumnsAreRejectedWithTheFileName() throws Exception {
        String profile = "Given Name,Family Name\nEfan,McComas\n";

        String message = rejection(zip(Map.of("watchlist.csv", profile)));

        assertTrue(message.startsWith("watchlist.csv"), message);
    }

    @Test
    void notAZipIsRejected() {
        assertTrue(rejection("Date,Name\n".getBytes(StandardCharsets.UTF_8)).contains("isn't a zip"));
    }

    // Zeros compress ~1000:1. The budget counts inflated bytes, including entries we throw away
    @Test
    void decompressionBombIsRejected() throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("watchlist.csv", WATCHLIST);
        files.put("likes/films.csv", "0".repeat(10_000));

        InvalidExportException e = assertThrows(InvalidExportException.class,
                () -> ExportReader.read(new ByteArrayInputStream(zip(files)), 5_000));

        assertEquals(ExportReader.NOT_AN_EXPORT, e.getMessage());
    }

    // Each custom list is its own file under lists/, and heavy users have hundreds
    @Test
    void manyListsAreAccepted() throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("watchlist.csv", WATCHLIST);
        for (int i = 0; i < 500; i++) files.put("lists/list-" + i + ".csv", "x");

        assertEquals(2, read(zip(files)).watchlist().entries().size());
    }

    @Test
    void tooManyEntriesAreRejected() throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("watchlist.csv", WATCHLIST);
        for (int i = 0; i < ExportReader.MAX_ENTRIES; i++) files.put("likes/" + i + ".csv", "x");

        assertEquals(ExportReader.NOT_AN_EXPORT, rejection(zip(files)));
    }

    @Test
    void pathTraversalIsRejected() throws Exception {
        Map<String, String> files = new LinkedHashMap<>();
        files.put("watchlist.csv", WATCHLIST);
        files.put("../../.bashrc", "echo pwned");

        assertEquals(ExportReader.NOT_AN_EXPORT, rejection(zip(files)));
    }

    // Two watchlist.csv entries: which one is real is ambiguous, so refuse rather than guess
    @Test
    void duplicateEntryIsRejected() throws Exception {
        byte[] zip = RawZip.of("watchlist.csv", WATCHLIST, "watchlist.csv", WATCHLIST);

        assertEquals(ExportReader.NOT_AN_EXPORT, rejection(zip));
    }

    @Test
    void oversizedCsvIsRejected() throws Exception {
        String huge = WATCHLIST + "x".repeat(ExportReader.MAX_CSV_BYTES);

        assertEquals("watchlist.csv is too large.", rejection(zip(Map.of("watchlist.csv", huge))));
    }

    // 4MB of short rows is still ~100,000 TMDB lookups
    @Test
    void tooManyRowsAreRejected() throws Exception {
        String header = "Date,Name,Year,Letterboxd URI\n";
        String row = "2024-10-22,Suzume,2022,https://boxd.it/a\n";
        int max = ExportReader.MAX_WATCHLIST_ROWS;

        assertEquals(max, read(zip(Map.of("watchlist.csv", header + row.repeat(max)))).watchlist().entries().size());
        assertTrue(rejection(zip(Map.of("watchlist.csv", header + row.repeat(max + 1)))).contains("more than"));
    }

    // 0xFF is never valid UTF-8
    @Test
    void malformedEntryNameIsRejected() {
        byte[] zip = RawZip.withRawName(new byte[]{(byte) 0xff, 'a'}, WATCHLIST);

        assertEquals(ExportReader.NOT_AN_EXPORT, rejection(zip));
    }

    // Error text goes back in the response so it's clipped
    @Test
    void longMessagesAreClipped() throws Exception {
        String hugeHeader = "x".repeat(10_000) + "\n";
        String hugeYear = WATCHLIST + "2024-01-01,Long,"  + "9".repeat(10_000) + ",https://boxd.it/l\n";

        assertTrue(rejection(zip(Map.of("watchlist.csv", hugeHeader))).length() <= LetterboxdCsv.MAX_MESSAGE_LENGTH);
        String skipped = read(zip(Map.of("watchlist.csv", hugeYear))).watchlist().skipped().get(0);
        assertTrue(skipped.length() <= LetterboxdCsv.MAX_MESSAGE_LENGTH, skipped);
    }

    /*
        ZipOutputStream refuses to write two entries with the same name, so a hostile zip has to be
        built by hand: one local file header per entry, stored uncompressed. That is all
        ZipInputStream reads; the central directory at the end of a real zip is never consulted.
     */
    private static final class RawZip {
        static byte[] of(String... namesAndContents) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            for (int i = 0; i < namesAndContents.length; i += 2) {
                entry(out, namesAndContents[i].getBytes(StandardCharsets.UTF_8),
                        namesAndContents[i + 1].getBytes(StandardCharsets.UTF_8));
            }
            return out.toByteArray();
        }

        // For names a String can't hold, e.g. invalid UTF-8
        static byte[] withRawName(byte[] name, String content) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            entry(out, name, content.getBytes(StandardCharsets.UTF_8));
            return out.toByteArray();
        }

        private static void entry(ByteArrayOutputStream out, byte[] name, byte[] data) {
            CRC32 crc = new CRC32();
            crc.update(data);

            writeInt(out, 0x04034b50);           // local file header signature
            writeShort(out, 20);                 // version needed
            writeShort(out, 0);                  // flags
            writeShort(out, 0);                  // method: stored
            writeInt(out, 0);                    // modified time and date
            writeInt(out, (int) crc.getValue());
            writeInt(out, data.length);          // compressed size
            writeInt(out, data.length);          // uncompressed size
            writeShort(out, name.length);
            writeShort(out, 0);                  // extra field length
            out.writeBytes(name);
            out.writeBytes(data);
        }

        // Zip headers are little-endian
        private static void writeShort(ByteArrayOutputStream out, int v) {
            out.write(v & 0xff);
            out.write((v >>> 8) & 0xff);
        }

        private static void writeInt(ByteArrayOutputStream out, int v) {
            writeShort(out, v & 0xffff);
            writeShort(out, (v >>> 16) & 0xffff);
        }
    }
}
