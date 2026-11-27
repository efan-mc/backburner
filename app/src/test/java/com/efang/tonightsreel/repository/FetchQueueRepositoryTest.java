package com.efang.tonightsreel.repository;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.repository.FetchQueueRepository.QueuedFilm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

/*
    now(); fixed for a whole transaction, so inside one test
    due: means next_attempt_at <= the moment the test started
 */
@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class FetchQueueRepositoryTest {

    private static final Duration LEASE = Duration.ofMinutes(5);

    @Autowired
    FetchQueueRepository queue;

    @Autowired
    JdbcClient db;

    @Test
    void claimTakesDueRowsAndLeasesThem() {
        enqueue("Snatch", 2000, "now()");
        enqueue("Heat", 1995, "now()");
        enqueue("Suzume", 2022, "now() + interval '1 hour'");

        List<QueuedFilm> claimed = queue.claim(10, LEASE);

        assertEquals(List.of("Heat", "Snatch"), claimed.stream().map(QueuedFilm::title).sorted().toList());
        assertEquals(List.of(), queue.claim(10, LEASE));
    }

    @Test
    void claimTakesAtMostLimit() {
        enqueue("Snatch", 2000, "now()");
        enqueue("Heat", 1995, "now()");

        assertEquals(1, queue.claim(1, LEASE).size());
    }

    // Stands in for a worker that died mid-fetch
    @Test
    void expiredLeaseIsClaimedAgain() {
        enqueue("Snatch", 2000, "now()");
        queue.claim(10, Duration.ZERO);

        assertEquals(1, queue.claim(10, LEASE).size());
    }

    @Test
    void completeRemovesTheRow() {
        enqueue("Snatch", 2000, "now()");

        queue.complete("Snatch", 2000);

        assertEquals(0, db.sql("SELECT count(*) FROM film_fetch_queue").query(Integer.class).single());
    }

    @Test
    void retryCountsAnAttemptAndWaits() {
        enqueue("Snatch", 2000, "now()");

        queue.retry("Snatch", 2000, Duration.ofMinutes(1), "TMDB GET failed: 500");

        assertEquals(List.of(), queue.claim(10, LEASE));
        assertEquals("TMDB GET failed: 500", db.sql("SELECT last_error FROM film_fetch_queue").query(String.class).single());
        assertEquals(1, attemptsAfterDelay());
    }

    @Test
    void releaseWaitsWithoutCountingAnAttempt() {
        enqueue("Snatch", 2000, "now()");

        queue.release("Snatch", 2000, Duration.ofMinutes(1));

        assertEquals(List.of(), queue.claim(10, LEASE));
        assertEquals(0, attemptsAfterDelay());
    }

    @Test
    void nextDueIsTheEarliestRow() {
        assertEquals(java.util.Optional.empty(), queue.nextDue());

        enqueue("Snatch", 2000, "now() + interval '1 hour'");
        enqueue("Heat", 1995, "now() + interval '10 minutes'");

        java.time.Duration wait = java.time.Duration.between(java.time.Instant.now(), queue.nextDue().orElseThrow());
        assertTrue(wait.toMinutes() >= 8 && wait.toMinutes() <= 10, wait.toString());
    }

    // Moves the row back to due and claims it, to read attempts the way the worker will
    private int attemptsAfterDelay() {
        db.sql("UPDATE film_fetch_queue SET next_attempt_at = now()").update();
        return queue.claim(10, LEASE).get(0).attempts();
    }

    private void enqueue(String title, int year, String nextAttemptAt) {
        db.sql("INSERT INTO film_fetch_queue (title, year, next_attempt_at) VALUES (:title, :year, " + nextAttemptAt + ")")
                .param("title", title)
                .param("year", year)
                .update();
    }
}
