package com.efang.tonightsreel.service;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.core.FilmDetails;
import com.efang.tonightsreel.core.MatchRule;
import com.efang.tonightsreel.core.TmdbFilm;
import com.efang.tonightsreel.repository.FilmRepository;
import com.efang.tonightsreel.service.FakeTmdb.Reply;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
    Worker against a fake TMDB and the real database.
    Not @Transactional, the worker commits on its own threads
 */
@SpringBootTest(properties = {"fetch.max-concurrent=2", "fetch.batch-size=16"})
@Import(TestcontainersConfig.class)
class FetchWorkerTest {

    static final FakeTmdb FAKE = start();

    @DynamicPropertySource
    static void tmdb(DynamicPropertyRegistry registry) {
        registry.add("tmdb.base-url", FAKE::base);
    }

    @Autowired
    FetchWorker worker;

    @Autowired
    FilmRepository films;

    @Autowired
    JdbcClient db;

    @AfterEach
    void cleanUp() {
        FAKE.reset();
        db.sql("DELETE FROM film_fetch_queue").update();
        db.sql("DELETE FROM title_matches").update();
        db.sql("DELETE FROM films").update();
    }

    @AfterAll
    static void stop() {
        FAKE.close();
    }

    @Test
    void matchedFilmIsSavedAndLeavesTheQueue() {
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", Reply.ok(search(949, "Heat", "1995-12-15")));
        FAKE.details.put(949, Reply.ok(details(949, "Heat", "1995-12-15")));

        assertEquals(1, worker.runOnce());

        assertEquals("EXACT", rule("Heat", 1995));
        assertEquals("Heat", db.sql("SELECT title FROM films WHERE tmdb_id = 949").query(String.class).single());
        assertEquals(0, queued());
    }

    @Test
    void noMatchIsSavedAsFailedWithoutFetchingDetails() {
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", Reply.ok(search(1, "Heat", "1972-01-01")));

        worker.runOnce();

        assertEquals("FAILED", rule("Heat", 1995));
        assertEquals(0, FAKE.detailCalls.get());
        assertEquals(0, queued());
    }

    // The shared catalog means a second spelling of a known film costs one search, no details
    @Test
    void filmAlreadyInTheCatalogOnlyGetsLinked() {
        films.saveMatch("Heat", 1995, film(949, "Heat"), MatchRule.EXACT);
        enqueue("Heat", 1996, 0);
        FAKE.searches.put("Heat", Reply.ok(search(949, "Heat", "1995-12-15")));

        worker.runOnce();

        assertEquals("YEAR_OFF_BY_ONE", rule("Heat", 1996));
        assertEquals(0, FAKE.detailCalls.get());
        assertEquals(0, queued());
    }

    @Test
    void rateLimitPutsItBackWithoutAnAttempt() {
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", new Reply(429, "30", ""));

        worker.runOnce();

        assertEquals(0, attempts("Heat", 1995));
        assertTrue(waitSeconds("Heat", 1995) > 25);
        assertNull(rule("Heat", 1995));
    }

    @Test
    void errorCountsAnAttemptAndBacksOff() {
        enqueue("Heat", 1995, 2);
        FAKE.searches.put("Heat", new Reply(500, null, ""));

        worker.runOnce();

        assertEquals(3, attempts("Heat", 1995));
        // Third failure waits 30s * 2^2
        assertTrue(waitSeconds("Heat", 1995) > 110);
        assertTrue(db.sql("SELECT last_error FROM film_fetch_queue").query(String.class).single().contains("500"));
        assertNull(rule("Heat", 1995));
    }

    @Test
    void givesUpAfterTheLastAttempt() {
        enqueue("Heat", 1995, 4);
        FAKE.searches.put("Heat", new Reply(500, null, ""));

        worker.runOnce();

        assertEquals("FAILED", rule("Heat", 1995));
        assertEquals(0, queued());
    }

    // The semaphore is the only thing stopping 12 virtual threads all calling TMDB together
    @Test
    void neverMoreThanMaxConcurrentAtTmdb() {
        for (int i = 0; i < 12; i++) {
            enqueue("Film" + i, 2000, 0);
            FAKE.searches.put("Film" + i, Reply.ok("{\"results\": []}"));
        }
        FAKE.delayMillis = 100;

        worker.runOnce();

        assertEquals(12, FAKE.searchCalls.get());
        assertEquals(2, FAKE.maxInFlight.get());
        assertEquals(0, queued());
    }

    @Test
    void staleRatingIsRefreshedAndMetadataLeftAlone() {
        films.saveMatch("Heat", 1995, film(949, "Heat"), MatchRule.EXACT);
        age(949);
        FAKE.details.put(949, Reply.ok("{\"id\": 949, \"title\": \"Heat\", \"vote_average\": 8.3}"));

        assertEquals(1, worker.refreshOnce());

        assertEquals(8.3, db.sql("SELECT vote_average FROM films WHERE tmdb_id = 949").query(Double.class).single());
        assertFalse(stale("rating_fetched_at"));
        assertTrue(stale("metadata_fetched_at"));
    }

    @Test
    void freshRatingIsNotFetched() {
        films.saveMatch("Heat", 1995, film(949, "Heat"), MatchRule.EXACT);

        assertEquals(0, worker.refreshOnce());
        assertEquals(0, FAKE.detailCalls.get());
    }

    @Test
    void refreshErrorKeepsTheOldRatingUntilNextCycle() {
        films.saveMatch("Heat", 1995, film(949, "Heat"), MatchRule.EXACT);
        age(949);
        FAKE.details.put(949, new Reply(500, null, ""));

        worker.refreshOnce();

        assertEquals(7.9, db.sql("SELECT vote_average FROM films WHERE tmdb_id = 949").query(Double.class).single());
        assertFalse(stale("rating_fetched_at"));
    }

    @Test
    void refreshRateLimitLeavesItStale() {
        films.saveMatch("Heat", 1995, film(949, "Heat"), MatchRule.EXACT);
        age(949);
        FAKE.details.put(949, new Reply(429, "30", ""));

        worker.refreshOnce();

        assertTrue(stale("rating_fetched_at"));
    }

    // Refresh shares the queue's permits, so it can't push TMDB past the cap either
    @Test
    void refreshNeverMoreThanMaxConcurrentAtTmdb() {
        for (int id = 1; id <= 6; id++) {
            films.saveMatch("Film" + id, 2000, film(id, "Film" + id), MatchRule.EXACT);
            age(id);
            FAKE.details.put(id, Reply.ok("{\"id\": " + id + ", \"title\": \"Film\", \"vote_average\": 7.0}"));
        }
        FAKE.delayMillis = 100;

        assertEquals(6, worker.refreshOnce());

        assertEquals(6, FAKE.detailCalls.get());
        assertEquals(2, FAKE.maxInFlight.get());
    }

    // Both fetched-at columns pushed back past the 30 day limit
    private void age(int tmdbId) {
        db.sql("""
                        UPDATE films SET rating_fetched_at = now() - interval '31 days',
                                         metadata_fetched_at = now() - interval '31 days'
                        WHERE tmdb_id = :id""")
                .param("id", tmdbId)
                .update();
    }

    // Column is a parameter of this test helper only, never user input
    private boolean stale(String column) {
        return db.sql("SELECT " + column + " < now() - interval '30 days' FROM films")
                .query(Boolean.class)
                .single();
    }

    private void enqueue(String title, int year, int attempts) {
        db.sql("INSERT INTO film_fetch_queue (title, year, attempts) VALUES (:title, :year, :attempts)")
                .param("title", title)
                .param("year", year)
                .param("attempts", attempts)
                .update();
    }

    private int queued() {
        return db.sql("SELECT count(*) FROM film_fetch_queue").query(Integer.class).single();
    }

    private int attempts(String title, int year) {
        return db.sql("SELECT attempts FROM film_fetch_queue WHERE title = :title AND year = :year")
                .param("title", title)
                .param("year", year)
                .query(Integer.class)
                .single();
    }

    // How far in the future the row is next due
    private double waitSeconds(String title, int year) {
        return db.sql("""
                        SELECT extract(epoch FROM next_attempt_at - now()) FROM film_fetch_queue
                        WHERE title = :title AND year = :year""")
                .param("title", title)
                .param("year", year)
                .query(Double.class)
                .single();
    }

    private String rule(String title, int year) {
        return db.sql("SELECT rule FROM title_matches WHERE title = :title AND year = :year")
                .param("title", title)
                .param("year", year)
                .query(String.class)
                .optional()
                .orElse(null);
    }

    private static String search(int id, String title, String releaseDate) {
        return """
                {"results": [{"id": %d, "title": "%s", "original_title": "%s",
                              "release_date": "%s", "vote_count": 100, "popularity": 1.0}]}"""
                .formatted(id, title, title, releaseDate);
    }

    private static String details(int id, String title, String releaseDate) {
        return """
                {"id": %d, "title": "%s", "runtime": 170, "poster_path": "/p.jpg",
                 "release_date": "%s", "vote_average": 7.9, "genres": [{"name": "Crime"}]}"""
                .formatted(id, title, releaseDate);
    }

    private static TmdbFilm film(int id, String title) {
        return new TmdbFilm(new FilmDetails(id, "1995-12-15", 7.9, List.of(), List.of(), List.of()), title, 170, null,
                null, null, null, List.of());
    }

    private static FakeTmdb start() {
        try {
            return new FakeTmdb();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}