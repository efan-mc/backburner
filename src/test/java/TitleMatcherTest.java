import com.efang.Candidate;
import com.efang.MatchRule;
import com.efang.TitleMatcher;
import com.efang.WatchlistEntry;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
public class TitleMatcherTest {

    // Testing Objects
    private static WatchlistEntry entry(String name, int year) {
        return new WatchlistEntry(name, year,
                LocalDate.of(2024, 10, 22), "https://boxd.it/x");
    }

    private static Candidate candidate(int id, String title, String date,
                                       int votes){
        return new Candidate(id, title, title, date, votes, 1.0);
    }

    // Checks MatchRule
    @Test
    void exactTitleAndYearMatches() {
        var result = TitleMatcher.match(
                entry("Snatch", 2000),
                List.of(candidate(107, "Snatch", "2000-09-01", 10307)));

        assertEquals(MatchRule.EXACT, result.rule());
        assertEquals(107, result.pick().tmdbId());
        assertTrue(result.confident());
    }
}
