package com.efang.tonightsreel.repository;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.core.FilmDetails;
import com.efang.tonightsreel.core.MatchRule;
import com.efang.tonightsreel.core.TmdbFilm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Array;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class FilmRepositoryTest {

    private static final TmdbFilm SNATCH = new TmdbFilm(
            new FilmDetails(107, "2000-09-01", 7.8, List.of("Crime", "Comedy"), List.of("diamond heist"), List.of("Guy Ritchie")),
            "Snatch", 103, "/snatch.jpg", "/snatch-wide.jpg", "A stolen diamond.", "Stealin' stones.",
            List.of("Jason Statham", "Brad Pitt"));

    @Autowired
    FilmRepository films;

    @Autowired
    JdbcClient db;

    @Test
    void savesTheFilmAndItsMatch() throws Exception {
        films.saveMatch("Snatch", 2000, SNATCH, MatchRule.EXACT);

        Map<String, Object> film = db.sql("SELECT * FROM films WHERE tmdb_id = 107").query().singleRow();
        assertEquals("Snatch", film.get("title"));
        assertEquals(LocalDate.of(2000, 9, 1), ((java.sql.Date) film.get("release_date")).toLocalDate());
        assertEquals(103, ((Number) film.get("runtime_minutes")).intValue());
        assertEquals("/snatch.jpg", film.get("poster_path"));
        assertArrayEquals(new String[]{"Crime", "Comedy"}, (String[]) ((Array) film.get("genres")).getArray());
        assertArrayEquals(new String[]{"Guy Ritchie"}, (String[]) ((Array) film.get("directors")).getArray());
        assertEquals("/snatch-wide.jpg", film.get("backdrop_path"));
        assertEquals("A stolen diamond.", film.get("overview"));
        assertEquals("Stealin' stones.", film.get("tagline"));
        assertArrayEquals(new String[]{"Jason Statham", "Brad Pitt"}, (String[]) ((Array) film.get("top_cast")).getArray());
        assertEquals("EXACT", rule("Snatch", 2000));
    }

    // Re-fetching overwrites, never duplicates
    @Test
    void savingAgainUpdatesTheFilm() {
        films.saveMatch("Snatch", 2000, SNATCH, MatchRule.EXACT);
        TmdbFilm rerated = new TmdbFilm(new FilmDetails(107, "2000-09-01", 8.1, List.of(), List.of(), List.of()),
                "Snatch", 103, "/snatch.jpg", null, null, null, List.of());

        films.saveMatch("Snatch", 2000, rerated, MatchRule.EXACT);

        assertEquals(8.1, db.sql("SELECT vote_average FROM films WHERE tmdb_id = 107").query(Double.class).single());
        assertEquals(1, db.sql("SELECT count(*) FROM title_matches").query(Integer.class).single());
    }

    // Two Letterboxd spellings can land on the same TMDB film
    @Test
    void twoTitlesCanMatchOneFilm() {
        films.saveMatch("Snatch", 2000, SNATCH, MatchRule.EXACT);
        films.saveMatch("Snatch.", 2001, SNATCH, MatchRule.YEAR_OFF_BY_ONE);

        assertEquals(1, db.sql("SELECT count(*) FROM films").query(Integer.class).single());
        assertEquals("YEAR_OFF_BY_ONE", rule("Snatch.", 2001));
    }

    @Test
    void failedMatchIsRememberedWithoutAFilm() {
        films.saveFailed("Mystery Film", 1999);

        assertEquals("FAILED", rule("Mystery Film", 1999));
        assertTrue(db.sql("SELECT tmdb_id IS NULL FROM title_matches WHERE title = 'Mystery Film'").query(Boolean.class).single());
    }

    // A retry that finds it later replaces the FAILED row
    @Test
    void laterMatchReplacesAFailure() {
        films.saveFailed("Snatch", 2000);

        films.saveMatch("Snatch", 2000, SNATCH, MatchRule.EXACT);

        assertEquals("EXACT", rule("Snatch", 2000));
    }

    // TMDB sends "" or leaves it out
    @Test
    void unreleasedFilmHasNoReleaseDate() {
        films.saveMatch("Untitled", 2027, unreleased(998, ""), MatchRule.EXACT);
        films.saveMatch("Untitled 2", 2027, unreleased(999, null), MatchRule.EXACT);

        assertEquals(2, db.sql("SELECT count(*) FROM films WHERE release_date IS NULL").query(Integer.class).single());
    }

    private static TmdbFilm unreleased(int id, String releaseDate) {
        return new TmdbFilm(new FilmDetails(id, releaseDate, 0, List.of(), List.of(), List.of()), "Untitled", null, null, null, null, null, List.of());
    }

    private String rule(String title, int year) {
        return db.sql("SELECT rule FROM title_matches WHERE title = :title AND year = :year")
                .param("title", title)
                .param("year", year)
                .query(String.class)
                .single();
    }
}
