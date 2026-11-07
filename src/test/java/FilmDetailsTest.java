import com.efang.FilmDetails;
import com.efang.Namespace;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class FilmDetailsTest {

    private static FilmDetails film(String releaseDate) {
        return new FilmDetails(1, releaseDate, 7.0,
                List.of("Crime", "Comedy"), List.of("heist"), List.of("Guy Ritchie"));
    }

    @Test
    void decadeIsYearRoundedDown() {
        assertEquals(List.of("2000s"), film("2000-09-01").tags(Namespace.DECADE));
        assertEquals(List.of("1990s"), film("1999-12-31").tags(Namespace.DECADE));
    }

    // No year means no decade tag, not a crash
    @Test
    void missingYearGivesNoDecadeTag() {
        assertEquals(List.of(), film(null).tags(Namespace.DECADE));
        assertEquals(List.of(), film("").tags(Namespace.DECADE));
    }

    @Test
    void otherNamespacesReturnTheirLists() {
        FilmDetails f = film("2000-09-01");

        assertEquals(List.of("Crime", "Comedy"), f.tags(Namespace.GENRE));
        assertEquals(List.of("heist"), f.tags(Namespace.KEYWORD));
        assertEquals(List.of("Guy Ritchie"), f.tags(Namespace.DIRECTOR));
    }
}
