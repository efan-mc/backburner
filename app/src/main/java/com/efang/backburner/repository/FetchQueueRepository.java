package com.efang.backburner.repository;
import com.efang.backburner.dto.JobsResponse;

import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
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

    // One claimed row. attempts is how many times it has failed so far
    public record QueuedFilm(String title, int year, int attempts) {}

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

    // Posters shown on the matching screen
    static final int POSTERS = 20;

    // No title_matches row yet means still queued or being fetched
    public JobsResponse progress(UUID member) {
        List<String> posters = posters(member);
        return db.sql("""
                        SELECT count(*) AS total,
                               count(tm.tmdb_id) AS matched,
                               count(*) FILTER (WHERE tm.rule = 'FAILED') AS failed,
                               count(*) FILTER (WHERE tm.title IS NULL) AS pending
                        FROM member_films mf
                        LEFT JOIN title_matches tm ON tm.title = mf.title AND tm.year = mf.year
                        WHERE mf.member_id = :member
                          AND (mf.on_watchlist OR mf.rating IS NOT NULL)""")
                .param("member", member)
                .query((rs, row) -> new JobsResponse(rs.getInt("total"), rs.getInt("matched"),
                        rs.getInt("failed"), rs.getInt("pending"), rs.getInt("pending") == 0, posters))
                .single();
    }

    // matched_at belongs to the shared catalog, so this is only roughly "newest for this member"
    private List<String> posters(UUID member) {
        return db.sql("""
                        SELECT f.poster_path
                        FROM member_films mf
                        JOIN title_matches tm ON tm.title = mf.title AND tm.year = mf.year
                        JOIN films f ON f.tmdb_id = tm.tmdb_id
                        WHERE mf.member_id = :member AND f.poster_path IS NOT NULL
                          AND (mf.on_watchlist OR mf.rating IS NOT NULL)
                        GROUP BY f.tmdb_id, f.poster_path
                        ORDER BY max(tm.matched_at) DESC
                        LIMIT :limit""")
                .param("member", member)
                .param("limit", POSTERS)
                .query(String.class)
                .list();
    }

    // When the earliest row is due, empty if the queue is empty. Leased rows count, they come back if a worker dies
    public Optional<Instant> nextDue() {
        return db.sql("SELECT next_attempt_at FROM film_fetch_queue ORDER BY next_attempt_at LIMIT 1")
                .query(Timestamp.class)
                .optional()
                .map(Timestamp::toInstant);
    }

    /*
        Leases up to limit due rows: pushes next_attempt_at forward so nobody else takes them.
        SKIP LOCKED lets other workers pass rows being claimed instead of waiting on them.
        A worker that crashes never completes its rows, so they come back when the lease runs out.
     */
    public List<QueuedFilm> claim(int limit, Duration lease) {
        return db.sql("""
                        UPDATE film_fetch_queue q
                        SET next_attempt_at = now() + make_interval(secs => :lease)
                        FROM (SELECT title, year FROM film_fetch_queue
                              WHERE next_attempt_at <= now()
                              ORDER BY next_attempt_at
                              LIMIT :limit
                              FOR UPDATE SKIP LOCKED) due
                        WHERE q.title = due.title AND q.year = due.year
                        RETURNING q.title, q.year, q.attempts""")
                .param("lease", (double) lease.toSeconds())
                .param("limit", limit)
                .query((rs, row) -> new QueuedFilm(rs.getString("title"), rs.getInt("year"), rs.getInt("attempts")))
                .list();
    }

    // Done, matched or given up on
    public void complete(String title, int year) {
        db.sql("DELETE FROM film_fetch_queue WHERE title = :title AND year = :year")
                .param("title", title)
                .param("year", year)
                .update();
    }

    // Failed, counts as an attempt and tries again after delay
    public void retry(String title, int year, Duration delay, String error) {
        db.sql("""
                        UPDATE film_fetch_queue
                        SET attempts = attempts + 1, last_error = left(:error, 500),
                            next_attempt_at = now() + make_interval(secs => :delay)
                        WHERE title = :title AND year = :year""")
                .param("title", title)
                .param("year", year)
                .param("delay", (double) delay.toSeconds())
                .param("error", error)
                .update();
    }

    // Titles given up on after errors go back in the queue with a fresh set of attempts. Returns how many
    public int requeueErrored() {
        return db.sql("""
                        INSERT INTO film_fetch_queue (title, year)
                        SELECT title, year FROM title_matches WHERE errored
                        ON CONFLICT DO NOTHING""")
                .update();
    }

    // TMDB said slow down, not the film's fault so no attempt counted
    public void release(String title, int year, Duration delay) {
        db.sql("""
                        UPDATE film_fetch_queue SET next_attempt_at = now() + make_interval(secs => :delay)
                        WHERE title = :title AND year = :year""")
                .param("title", title)
                .param("year", year)
                .param("delay", (double) delay.toSeconds())
                .update();
    }
}
