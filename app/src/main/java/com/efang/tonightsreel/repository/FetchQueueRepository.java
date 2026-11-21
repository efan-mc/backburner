package com.efang.tonightsreel.repository;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.UUID;

// Films waiting to be searched from TMDB
@Repository
public class FetchQueueRepository {

    // A member's films that need TMDB: on the watchlist (candidates) or rated (taste). Watched-only films don't
    private static final String NEEDS_TMDB = """
            FROM member_films mf
            WHERE mf.member_id = :member
              AND (mf.on_watchlist OR mf.rating IS NOT NULL)
              AND NOT EXISTS (SELECT 1 FROM title_matches tm
                              WHERE tm.title = mf.title AND tm.year = mf.year)""";

    private final JdbcClient db;

    public FetchQueueRepository(JdbcClient db) {
        this.db = db;
    }

    /*
        Queues the member's unmatched films and returns how many are waiting.
        ON CONFLICT: another member may have queued the same film already, which is the point of the shared catalog.
     */
    public int enqueueUnmatched(UUID member) {
        db.sql("INSERT INTO film_fetch_queue (title, year) SELECT mf.title, mf.year " + NEEDS_TMDB
                        + " ON CONFLICT DO NOTHING")
                .param("member", member)
                .update();

        return db.sql("SELECT count(*) " + NEEDS_TMDB)
                .param("member", member)
                .query(Integer.class)
                .single();
    }
}