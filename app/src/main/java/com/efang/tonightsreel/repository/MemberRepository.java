package com.efang.tonightsreel.repository;

import com.efang.tonightsreel.core.MemberFilm;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.Duration;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Who Uploaded and the films in their export
@Repository
public class MemberRepository {

    private final JdbcClient db;
    private final JdbcTemplate jdbc;

    public MemberRepository(JdbcClient db, JdbcTemplate jdbc) {
        this.db = db;
        this.jdbc = jdbc;
    }

    public UUID create(byte[] editTokenHash) {
        return db.sql("INSERT INTO members (edit_token_hash) VALUES (:hash) RETURNING id")
                .param("hash", editTokenHash)
                .query(UUID.class)
                .single();
    }

    // Same as create but with a fixed id, for the sample member. False if it already existed
    public boolean createWithId(UUID id, byte[] editTokenHash) {
        return db.sql("INSERT INTO members (id, edit_token_hash) VALUES (:id, :hash) ON CONFLICT (id) DO NOTHING")
                .param("id", id)
                .param("hash", editTokenHash)
                .update() == 1;
    }

    public Optional<byte[]> editTokenHash(UUID member) {
        return db.sql("SELECT edit_token_hash FROM members WHERE id = :member")
                .param("member", member)
                .query(byte[].class)
                .optional();
    }

    // A visit pushes back the 30 day purge
    public boolean touch(UUID member) {
        return db.sql("UPDATE members SET last_seen_at = now() WHERE id = :member")
                .param("member", member)
                .update() == 1;
    }

    // Marks every row of a member's that matched
    public int markSeen(UUID member, int tmdbId) {
        return db.sql("""
                        UPDATE member_films mf SET watched = true
                        FROM title_matches tm
                        WHERE tm.title = mf.title AND tm.year = mf.year
                          AND tm.tmdb_id = :film AND mf.member_id = :member""")
                .param("member", member)
                .param("film", tmdbId)
                .update();
    }

    // Retention: members idle longer than maxIdle go, their films cascade. keep is never deleted
    public int purgeIdle(Duration maxIdle, UUID keep) {
        return db.sql("""
                        DELETE FROM members
                        WHERE last_seen_at < now() - make_interval(secs => :idle) AND id <> :keep""")
                .param("idle", (double) maxIdle.toSeconds())
                .param("keep", keep)
                .update();
    }

    // Locks the member row until commit so re-uploads go one at a time
    public void lock(UUID member) {
        db.sql("SELECT id FROM members WHERE id = :member FOR UPDATE")
                .param("member", member)
                .query(UUID.class)
                .single();
    }

    public boolean exists(UUID member) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM members WHERE id = :member)")
                .param("member", member)
                .query(Boolean.class)
                .single();
    }

    public void replaceFilms(UUID member, List<MemberFilm> films) {
        db.sql("DELETE FROM member_films WHERE member_id = :member")
                .param("member", member)
                .update();

        // One round trip for the whole export rather than one per film
        jdbc.batchUpdate("""
                        INSERT INTO member_films (member_id, title, year, on_watchlist, date_added, rating, watched)
                        VALUES (?, ?, ?, ?, ?, ?, ?)""",
                films.stream()
                        .map(f -> new Object[]{member, f.title(), f.year(), f.onWatchlist(),
                                f.dateAdded(), f.rating(), f.watched()})
                        .toList());
    }

    public List<MemberFilm> films(UUID member) {
        return db.sql("""
                        SELECT title, year, date_added, rating, watched
                        FROM member_films WHERE member_id = :member
                        ORDER BY title, year""")
                .param("member", member)
                .query((rs, row) -> {
                    BigDecimal rating = rs.getBigDecimal("rating");
                    return new MemberFilm(rs.getString("title"), rs.getInt("year"),
                            rs.getObject("date_added", LocalDate.class),
                            rating == null ? null : rating.doubleValue(),
                            rs.getBoolean("watched"));
                })
                .list();
    }
}
