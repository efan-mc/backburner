package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.StringReader;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

public class MemberFilmTest {

    private static final String HEADER = "Date,Name,Year,Letterboxd URI\n";

    private static Export export(String watchlist, String ratings, String watched) throws IOException {
        return new Export(
                LetterboxdCsv.parse(new StringReader(HEADER + watchlist)),
                ratings == null ? Optional.empty() : Optional.of(LetterboxdCsv.parseRatings(
                        new StringReader("Date,Name,Year,Letterboxd URI,Rating\n" + ratings))),
                watched == null ? Optional.empty() : Optional.of(LetterboxdCsv.parse(new StringReader(HEADER + watched))));
    }

    @Test
    void watchlistFilmsCarryTheirDateAdded() throws IOException {
        List<MemberFilm> films = MemberFilm.fromExport(export(
                "2024-10-22,Suzume,2022,https://boxd.it/a\n", null, null));

        MemberFilm suzume = films.get(0);
        assertTrue(suzume.onWatchlist());
        assertEquals(LocalDate.of(2024, 10, 22), suzume.dateAdded());
        assertNull(suzume.rating());
        assertFalse(suzume.watched());
    }

    // An export without watched.csv: a film you rated is still a film you've seen
    @Test
    void ratedFilmsCountAsWatched() throws IOException {
        List<MemberFilm> films = MemberFilm.fromExport(export(
                "2024-10-22,Suzume,2022,https://boxd.it/a\n",
                "2024-10-21,The Godfather,1972,https://boxd.it/b,4.5\n", null));

        MemberFilm godfather = films.get(1);
        assertEquals(4.5, godfather.rating());
        assertTrue(godfather.watched());
        assertFalse(godfather.onWatchlist());
    }

    // Spec §9: the real export has no watchlist/watched overlap, so the exclusion case needs a fixture
    @Test
    void aFilmOnSeveralListsIsOneRow() throws IOException {
        List<MemberFilm> films = MemberFilm.fromExport(export(
                "2024-10-22,Snatch,2000,https://boxd.it/a\n",
                "2025-01-01,Snatch,2000,https://boxd.it/a,4.0\n",
                "2025-01-01,Snatch,2000,https://boxd.it/a\n"));

        assertEquals(1, films.size());
        MemberFilm snatch = films.get(0);
        assertTrue(snatch.onWatchlist());
        assertTrue(snatch.watched());
        assertEquals(4.0, snatch.rating());
    }

    // Same title, different year is a different film (remakes)
    @Test
    void yearIsPartOfTheKey() throws IOException {
        List<MemberFilm> films = MemberFilm.fromExport(export("""
                2024-10-22,Suspiria,1977,https://boxd.it/a
                2024-10-22,Suspiria,2018,https://boxd.it/b
                """, null, null));

        assertEquals(2, films.size());
    }
}