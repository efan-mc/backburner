import com.efang.LetterboxdCsv;
import com.efang.LetterboxdFilm;
import org.junit.jupiter.api.Test;

import org.junit.jupiter.api.io.TempDir;

import java.io.StringReader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

public class LetterboxdCsvTest {

    // Title header of Letterboxd CSV
    private static final String HEADER = "Date,Name,Year,Letterboxd URI\n";

    private static LetterboxdCsv.ParseResult parse(String body) throws Exception {
        return LetterboxdCsv.parse(new StringReader(HEADER + body));
    }

    // Using my CSV without importing to check parsing of lines
    @Test
    void parsesASingleRow() throws Exception {
        var result = parse("2024-10-22,Suzume,2022,https://boxd.it/yv7Y\n");
        assertEquals(1, result.entries().size());
        LetterboxdFilm e = result.entries().get(0);
        assertEquals("Suzume", e.name());
        assertEquals(2022, e.year());
        assertEquals(LocalDate.of(2024, 10, 22), e.dateAdded());
    }

    @Test
    void keepsCommasInsideQuotedTitles() throws Exception {
        var result = parse("2024-11-18,\"tick, tick... BOOM!\",2021,https://boxd.it/jz2e\n");
        assertEquals("tick, tick... BOOM!", result.entries().get(0).name());
    }

    @Test
    void headerOnlyReturnsEmpty() throws Exception {
        assertTrue(parse("").entries().isEmpty());
    }

    @Test
    void skipsBlankYearAndCountsIt() throws Exception {
        var result = parse("""
                2024-10-22,Suzume,2022,https://boxd.it/yv7Y
                2024-10-22,Mystery Film,,https://boxd.it/x
                """);
        assertEquals(1, result.entries().size());
        assertEquals(1, result.skippedCount());
    }

    // 3rd Iteration - reject a file that is not a watchlist
    @Test
    void rejectsFileThatIsNotAWatchlist() {
        String profileCsv = """
                Given Name,Family Name,Email Address,Location
                Efan,McComas,efan@example.com,Wales
                """;
        var ex = assertThrows(IllegalArgumentException.class,
                () -> LetterboxdCsv.parse(new StringReader(profileCsv)));
        assertTrue(ex.getMessage().contains("Letterboxd"),
                "message should name Letterboxd, was: " + ex.getMessage());
    }

    @Test
    void rejectsWatchlistMissingTheYearColumn() {
        String noYear = """
                Date,Name,Letterboxd URI
                2024-10-22,Suzume,https://boxd.it/yv7Y
                """;
        assertThrows(IllegalArgumentException.class,
                () -> LetterboxdCsv.parse(new StringReader(noYear)));
    }

    // 4th Iteration - read straight from a file on disk
    @Test
    void readsFromAPathOnDisk(@TempDir Path dir) throws Exception {
        Path csv = dir.resolve("watchlist.csv");
        Files.writeString(csv, HEADER + "2024-10-22,Suzume,2022,https://boxd.it/yv7Y\n");

        var result = LetterboxdCsv.parse(csv);

        assertEquals(1, result.entries().size());
        assertEquals("Suzume", result.entries().get(0).name());
    }

    @Test
    void resultListsCannotBeMutatedByCallers() throws Exception {
        var result = parse("2024-10-22,Suzume,2022,https://boxd.it/yv7Y\n");
        assertThrows(UnsupportedOperationException.class,
                () -> result.entries().add(null));
    }

}
