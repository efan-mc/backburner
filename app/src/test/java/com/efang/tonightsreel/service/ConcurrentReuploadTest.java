package com.efang.tonightsreel.service;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.Zips;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.repository.MemberRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.ByteArrayInputStream;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static com.efang.tonightsreel.Zips.WATCHLIST_HEADER;
import static java.util.concurrent.TimeUnit.SECONDS;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.fail;

/*
    Not @Transactional, needs two real transactions so cleans up by hand
 */
@SpringBootTest
@Import(TestcontainersConfig.class)
class ConcurrentReuploadTest {

    private static final String TOKEN = "test-token";
    private static final MemberFilm HEAT = new MemberFilm("Heat", 1995, LocalDate.of(2025, 1, 1), null, false);
    private static final byte[] HEAT_EXPORT = Zips.of("watchlist.csv", WATCHLIST_HEADER + "2025-01-01,Heat,1995,https://boxd.it/d\n");

    @Autowired
    UploadService uploads;

    @Autowired
    MemberRepository members;

    @Autowired
    TransactionTemplate tx;

    @Autowired
    JdbcClient db;

    private final ExecutorService threads = Executors.newFixedThreadPool(2);
    private UUID member;

    @AfterEach
    void cleanUp() {
        threads.shutdownNow();
        db.sql("DELETE FROM members WHERE id = :member").param("member", member).update();
        db.sql("DELETE FROM film_fetch_queue").update();
    }

    // Both write Heat, without the lock the second insert hits a duplicate key
    @Test
    void secondReuploadWaitsForTheFirst() throws Exception {
        member = members.create(EditTokens.hash(TOKEN));
        CountDownLatch firstHasWritten = new CountDownLatch(1);
        CountDownLatch commitFirst = new CountDownLatch(1);

        // Upload paused before commit
        Future<?> first = threads.submit(() -> tx.executeWithoutResult(status -> {
            members.lock(member);
            members.replaceFilms(member, List.of(HEAT));
            firstHasWritten.countDown();
            await(commitFirst);
        }));
        firstHasWritten.await();

        Future<?> second = threads.submit(() -> uploads.replace(member, TOKEN, new ByteArrayInputStream(HEAT_EXPORT)));
        waitUntilSomethingIsBlocked();
        commitFirst.countDown();

        first.get(10, SECONDS);
        second.get(10, SECONDS);
        assertEquals(List.of(HEAT), members.films(member));
    }

    // Polls Postgres until the second upload is waiting on a lock
    private void waitUntilSomethingIsBlocked() throws InterruptedException {
        for (int i = 0; i < 100; i++) {
            if (db.sql("SELECT EXISTS (SELECT 1 FROM pg_stat_activity WHERE wait_event_type = 'Lock')")
                    .query(Boolean.class).single()) {
                return;
            }
            Thread.sleep(50);
        }
        fail("the second upload never blocked");
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            throw new IllegalStateException(e);
        }
    }
}
