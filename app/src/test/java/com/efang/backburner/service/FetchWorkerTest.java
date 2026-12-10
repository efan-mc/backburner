package com.efang.backburner.service;

import com.efang.backburner.TestcontainersConfig;
import com.efang.backburner.core.FilmDetails;
import com.efang.backburner.core.MatchRule;
import com.efang.backburner.core.TmdbFilm;
import com.efang.backburner.repository.FilmRepository;
import com.efang.backburner.service.FakeTmdb.Reply;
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
import java.time.Duration;
import java.time.Instant;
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
        worker.wake();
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

    // Giving up after errors means TMDB was down, not that the film doesn't exist: the daily run tries again
    @Test
    void titleGivenUpOnAfterErrorsIsRetriedByTheDailyRun() {
        enqueue("Heat", 1995, 4);
        FAKE.searches.put("Heat", new Reply(500, null, ""));
        worker.runOnce();
        assertEquals("FAILED", rule("Heat", 1995));

        FAKE.searches.put("Heat", Reply.ok(search(949, "Heat", "1995-12-15")));
        FAKE.details.put(949, Reply.ok(details(949, "Heat", "1995-12-15")));
        worker.refreshRatings();
        worker.runOnce();

        assertEquals("EXACT", rule("Heat", 1995));
        assertEquals(0, queued());
    }

    // A real no-match isn't searched for again every day
    @Test
    void noMatchIsNotRetriedByTheDailyRun() {
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", Reply.ok(search(1, "Heat", "1972-01-01")));
        worker.runOnce();

        worker.refreshRatings();

        assertEquals(0, queued());
        assertEquals("FAILED", rule("Heat", 1995));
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

    // Idle with an empty queue, the worker stops asking the database until something is queued
    @Test
    void idleWorkerLeavesTheDatabaseAloneUntilWoken() {
        worker.poll();
        assertEquals(Instant.MAX, worker.nextDue());

        // A row appears without the event, as if another instance queued it: not picked up
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", Reply.ok(search(949, "Heat", "1995-12-15")));
        FAKE.details.put(949, Reply.ok(details(949, "Heat", "1995-12-15")));
        worker.poll();
        assertEquals(1, queued());

        worker.wake();
        worker.poll();
        assertEquals(0, queued());
        assertEquals("EXACT", rule("Heat", 1995));
    }

    /*
        The reason for the wake counter: a wake that lands while a batch is still at TMDB.
        Its rows may not have been visible to the "what's next" query, so the worker must check again
     */
    @Test
    void wakeDuringADrainIsNotLost() throws Exception {
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", Reply.ok("{\"results\": []}"));
        FAKE.delayMillis = 500;
        worker.wake();

        Thread polling = Thread.ofVirtual().start(worker::poll);
        while (FAKE.searchCalls.get() == 0) Thread.sleep(10);
        worker.wake();
        polling.join();

        assertEquals(Instant.MIN, worker.nextDue());
    }

    // "Retry-After: 0" still waits a few seconds, or the row would be reclaimed in a tight loop
    @Test
    void zeroRetryAfterStillWaits() {
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", new Reply(429, "0", ""));

        worker.runOnce();

        assertTrue(waitSeconds("Heat", 1995) > 3);
        assertEquals(0, attempts("Heat", 1995));
    }

    // After a failure the worker sleeps until the backoff is up, not every poll
    @Test
    void afterARetryTheNextCheckIsWhenTheBackoffEnds() {
        enqueue("Heat", 1995, 0);
        FAKE.searches.put("Heat", new Reply(500, null, ""));

        worker.wake();
        worker.poll();

        Duration wait = Duration.between(Instant.now(), worker.nextDue());
        assertTrue(wait.toSeconds() > 20 && wait.toSeconds() <= 30, wait.toString());
        assertEquals(1, attempts("Heat", 1995));
    }

    // TMDB allows 6 months of caching: old metadata is replaced in full, recent metadata only gets its rating
    @Test
    void oldMetadataIsRefetchedInFull() {
        films.saveMatch("Heat", 1995, film(949, "Heat"), MatchRule.EXACT);
        films.saveMatch("Snatch", 2000, film(107, "Snatch"), MatchRule.EXACT);
        db.sql("UPDATE films SET metadata_fetched_at = now() - interval '200 days', rating_fetched_at = now() - interval '31 days'")
                .update();
        db.sql("UPDATE films SET metadata_fetched_at = now() - interval '100 days' WHERE tmdb_id = 107").update();
        FAKE.details.put(949, Reply.ok("""
                {"id": 949, "title": "Heat", "vote_average": 8.2, "tagline": "A Los Angeles crime saga.",
                 "genres": [{"name": "Thriller"}]}"""));
        FAKE.details.put(107, Reply.ok("""
                {"id": 107, "title": "Snatch", "vote_average": 7.9, "tagline": "Changed", "genres": [{"name": "Western"}]}"""));

        // Heat's full refresh resets its rating too, so the rating pass only fetches Snatch: 2 calls, not 3
        assertEquals(2, worker.refreshOnce());
        assertEquals(2, FAKE.detailCalls.get());

        assertEquals("A Los Angeles crime saga.", db.sql("SELECT tagline FROM films WHERE tmdb_id = 949").query(String.class).single());
        assertEquals(8.2, db.sql("SELECT vote_average FROM films WHERE tmdb_id = 949").query(Double.class).single());
        assertFalse(db.sql("SELECT metadata_fetched_at < now() - interval '1 day' FROM films WHERE tmdb_id = 949").query(Boolean.class).single());
        // Snatch only had a stale rating, its metadata is left as it was
        assertEquals(7.9, db.sql("SELECT vote_average FROM films WHERE tmdb_id = 107").query(Double.class).single());
        assertNull(db.sql("SELECT tagline FROM films WHERE tmdb_id = 107").query(String.class).optional().orElse(null));
        assertTrue(db.sql("SELECT metadata_fetched_at < now() - interval '99 days' FROM films WHERE tmdb_id = 107").query(Boolean.class).single());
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