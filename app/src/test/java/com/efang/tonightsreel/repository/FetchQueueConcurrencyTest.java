package com.efang.tonightsreel.repository;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.repository.FetchQueueRepository.QueuedFilm;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;

@SpringBootTest
@Import(TestcontainersConfig.class)
class FetchQueueConcurrencyTest {

    private static final int FILMS = 400;
    private static final int WORKERS = 4;

    @Autowired
    FetchQueueRepository queue;

    @Autowired
    JdbcClient db;

    private final ExecutorService threads = Executors.newFixedThreadPool(WORKERS);

    @AfterEach
    void cleanUp() {
        threads.shutdownNow();
        db.sql("DELETE FROM film_fetch_queue").update();
    }

    @Test
    void workersNeverClaimTheSameRow() throws Exception {
        db.sql("INSERT INTO film_fetch_queue (title, year) SELECT 'Film ' || n, 2000 FROM generate_series(1, :n) n")
                .param("n", FILMS)
                .update();
        CountDownLatch start = new CountDownLatch(1);

        // Each worker claims small batches until the queue is empty
        List<Future<List<String>>> workers = new ArrayList<>();
        for (int i = 0; i < WORKERS; i++) {
            workers.add(threads.submit(() -> {
                start.await();
                List<String> mine = new ArrayList<>();
                List<QueuedFilm> batch;
                while (!(batch = queue.claim(5, Duration.ofMinutes(5))).isEmpty()) {
                    batch.forEach(f -> mine.add(f.title()));
                }
                return mine;
            }));
        }
        start.countDown();

        List<String> all = new ArrayList<>();
        for (Future<List<String>> worker : workers) all.addAll(worker.get(30, SECONDS));
        Set<String> distinct = new HashSet<>(all);

        assertEquals(all.size(), distinct.size(), "a row was claimed twice");
        assertEquals(FILMS, distinct.size());
    }
}
