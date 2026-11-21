package com.efang.tonightsreel;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class SchemaTest {

    @Autowired
    JdbcClient db;

    @Test
    void migrationsBuildBothPlanes() {
        List<String> tables = db.sql("""
                        SELECT table_name FROM information_schema.tables
                        WHERE table_schema = 'public' AND table_name <> 'flyway_schema_history'
                        ORDER BY table_name""")
                .query(String.class)
                .list();

        assertEquals(List.of("film_fetch_queue", "films", "member_films", "members", "title_matches"), tables);
    }

    @Test
    void matchPointingAtAFilmIsAccepted() {
        insertFilm(107);

        assertEquals(1, insertMatch(107, "EXACT"));
    }

    // Film inserted first, so the foreign key can't be what rejects it
    @Test
    void failedMatchCannotHaveAFilm() {
        insertFilm(107);

        assertThrows(DataIntegrityViolationException.class, () -> insertMatch(107, "FAILED"));
    }

    @Test
    void successfulMatchMustHaveAFilm() {
        assertThrows(DataIntegrityViolationException.class, () -> insertMatch(null, "EXACT"));
    }

    @Test
    void watchlistRowNeedsDateAdded() {
        UUID member = newMember();

        assertThrows(DataIntegrityViolationException.class, () -> db.sql("""
                        INSERT INTO member_films (member_id, title, year, on_watchlist)
                        VALUES (:member, 'Snatch', 2000, true)""")
                .param("member", member)
                .update());
    }

    @Test
    void ratingAboveFiveStarsIsRejected() {
        UUID member = newMember();

        assertThrows(DataIntegrityViolationException.class, () -> insertRating(member, 5.5));
    }

    // The 30-day purge only deletes members; their films must go with them
    @Test
    void deletingAMemberDeletesTheirFilms() {
        UUID member = newMember();
        insertRating(member, 4.5);

        db.sql("DELETE FROM members WHERE id = :member").param("member", member).update();

        int left = db.sql("SELECT count(*) FROM member_films WHERE member_id = :member")
                .param("member", member)
                .query(Integer.class)
                .single();
        assertEquals(0, left);
    }

    private UUID newMember() {
        return db.sql("INSERT INTO members DEFAULT VALUES RETURNING id")
                .query(UUID.class)
                .single();
    }

    private void insertFilm(int tmdbId) {
        db.sql("""
                        INSERT INTO films (tmdb_id, title, metadata_fetched_at, rating_fetched_at)
                        VALUES (:id, 'Snatch', now(), now())""")
                .param("id", tmdbId)
                .update();
    }

    private int insertMatch(Integer tmdbId, String rule) {
        return db.sql("""
                        INSERT INTO title_matches (title, year, tmdb_id, rule)
                        VALUES ('Snatch', 2000, :id, :rule)""")
                .param("id", tmdbId)
                .param("rule", rule)
                .update();
    }

    private void insertRating(UUID member, double rating) {
        db.sql("""
                        INSERT INTO member_films (member_id, title, year, rating, watched)
                        VALUES (:member, 'Snatch', 2000, :rating, true)""")
                .param("member", member)
                .param("rating", rating)
                .update();
    }
}
