import com.efang.WatchlistCsv;
import com.efang.WatchlistEntry;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

public class WatchlistCsvTest {

    // Title header of Letterboxd CSV
    private static final String HEADER = "Date,Name,Year,Letterboxd URI\n";

    private static WatchlistCsv.ParseResult parse(String body) throws Exception {
        return WatchlistCsv.parse(new StringReader(HEADER + body));
    }

    // Using my CSV without importing to check parsing of lines
    @Test
    void parsesASingleRow() throws Exception {
        var result = parse("2024-10-22,Suzume,2022,https://boxd.it/yv7Y\n");
        assertEquals(1, result.entries().size());
        WatchlistEntry e = result.entries().get(0);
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

//    @Test
//    void skipsBlankYearAndCountsIt() throws Exception {
//        var result = parse("""
//                2024-10-22,Suzume,2022,https://boxd.it/yv7Y
//                2024-10-22,Mystery Film,,https://boxd.it/x
//                """);
//        assertEquals(1, result.entries().size());
//        assertEquals(1, result.skippedCount());
//    }

}
