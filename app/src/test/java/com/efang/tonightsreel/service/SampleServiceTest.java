package com.efang.tonightsreel.service;

import com.efang.tonightsreel.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/*
    The only context with the sample switched on. Its own container, so the startup member
    doesn't leak into other tests' counts
 */
@SpringBootTest(properties = "sample.enabled=true")
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SampleServiceTest {

    private static final UUID SAMPLE = UUID.fromString("5a3b1e00-0000-4000-8000-000000000001");

    @Autowired
    MockMvc mvc;

    @Autowired
    SampleService sample;

    @Autowired
    RetentionJob retention;

    @Autowired
    JdbcClient db;

    // Built at startup from the fixture zip: 36 watchlist, 50 ratings, 60 watched, with overlap
    @Test
    void startupBuildsTheSampleMemberFromTheFixture() {
        assertEquals(1, count("SELECT count(*) FROM members WHERE id = '" + SAMPLE + "'"));
        assertEquals(36, count("SELECT count(*) FROM member_films WHERE member_id = '" + SAMPLE + "' AND on_watchlist"));
        assertEquals(50, count("SELECT count(*) FROM member_films WHERE member_id = '" + SAMPLE + "' AND rating IS NOT NULL"));
        assertTrue(count("SELECT count(*) FROM film_fetch_queue") >= 86, "queued for TMDB");
    }

    @Test
    void buttonReturnsTheSameSampleEveryTime() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/members/sample"))
                    .andExpect(status().isOk())
                    .andExpect(jsonPath("$.memberId").value(SAMPLE.toString()))
                    .andExpect(jsonPath("$.sample").value(true));
        }
        assertEquals(1, count("SELECT count(*) FROM members WHERE id = '" + SAMPLE + "'"));
    }

    // Nobody holds the sample's token
    @Test
    void sampleCannotBeMarkedSeen() throws Exception {
        mvc.perform(post("/api/members/{m}/films/{f}/seen", SAMPLE, 1).header("Authorization", "Bearer guess"))
                .andExpect(status().isForbidden());
    }

    // Two first clicks at once still build one sample with one set of films
    @Test
    void concurrentBuildsMakeOneSample() throws Exception {
        db.sql("DELETE FROM members WHERE id = :id").param("id", SAMPLE).update();

        var results = new java.util.ArrayList<java.util.concurrent.Future<UUID>>();
        try (var threads = java.util.concurrent.Executors.newFixedThreadPool(4)) {
            var start = new java.util.concurrent.CountDownLatch(1);
            for (int i = 0; i < 4; i++) results.add(threads.submit(() -> { start.await(); return sample.ensure(); }));
            start.countDown();
        }

        // get() rethrows anything a thread hit, so a losing caller can't fail silently
        for (var result : results) assertEquals(SAMPLE, result.get());
        assertEquals(1, count("SELECT count(*) FROM members WHERE id = '" + SAMPLE + "'"));
        assertEquals(36, count("SELECT count(*) FROM member_films WHERE member_id = '" + SAMPLE + "' AND on_watchlist"));
    }

    @Test
    void purgeNeverTakesTheSample() {
        db.sql("UPDATE members SET last_seen_at = now() - interval '90 days' WHERE id = :id").param("id", SAMPLE).update();

        retention.purge();

        assertEquals(1, count("SELECT count(*) FROM members WHERE id = '" + SAMPLE + "'"));
        db.sql("UPDATE members SET last_seen_at = now() WHERE id = :id").param("id", SAMPLE).update();
    }

    private int count(String sql) {
        return db.sql(sql).query(Integer.class).single();
    }
}
