package com.efang.backburner.repository;

import com.efang.backburner.core.FilmDetails;
import com.efang.backburner.core.MatchRule;
import com.efang.backburner.core.TmdbFilm;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.time.Duration;
import java.util.List;

// Shared catalogue: TMDB films and which Letterboxd (title, year) each one matched
@Repository
public class FilmRepository {
    private final JdbcClient db;

    public FilmRepository(JdbcClient db) {
        this.db = db;
    }

    // Upserts both, a re-fetch overwrites the old copy
    public void saveMatch(String title, int year, TmdbFilm film, MatchRule rule) {
        saveDetails(film);
        saveRule(title, year, film.details().tmdbId(), rule);
    }

    // The whole catalogue row, both fetched-at times reset
    public void saveDetails(TmdbFilm film) {
        FilmDetails d = film.details();
        db.sql("""
                        INSERT INTO films (tmdb_id, title, release_date, runtime_minutes, poster_path, vote_average,
                                           genres, keywords, directors, backdrop_path, overview, tagline, top_cast,
                                           metadata_fetched_at, rating_fetched_at)
                        VALUES (:id, :title, :releaseDate, :runtime, :poster, :vote,
                                :genres, :keywords, :directors, :backdrop, :overview, :tagline, :cast,
                                now(), now())
                        ON CONFLICT (tmdb_id) DO UPDATE SET
                            title = EXCLUDED.title, release_date = EXCLUDED.release_date,
                            runtime_minutes = EXCLUDED.runtime_minutes, poster_path = EXCLUDED.poster_path,
                            vote_average = EXCLUDED.vote_average, genres = EXCLUDED.genres,
                            keywords = EXCLUDED.keywords, directors = EXCLUDED.directors,
                            backdrop_path = EXCLUDED.backdrop_path, overview = EXCLUDED.overview,
                            tagline = EXCLUDED.tagline, top_cast = EXCLUDED.top_cast,
                            metadata_fetched_at = now(), rating_fetched_at = now()""")
                .param("id", d.tmdbId())
                .param("title", film.title())
                .param("releaseDate", releaseDate(d.releaseDate()))
                .param("runtime", film.runtimeMinutes())
                .param("poster", film.posterPath())
                .param("vote", d.voteAverage())
                .param("genres", d.genres().toArray(String[]::new))
                .param("keywords", d.keywords().toArray(String[]::new))
                .param("directors", d.directors().toArray(String[]::new))
                .param("backdrop", film.backdropPath())
                .param("overview", film.overview())
                .param("tagline", film.tagline())
                .param("cast", film.topCast().toArray(String[]::new))
                .update();
    }

    public void saveLink(String title, int year, int tmdbId, MatchRule rule) {
        saveRule(title, year, tmdbId, rule);
    }

    public boolean exists(int tmdbId) {
        return db.sql("SELECT EXISTS (SELECT 1 FROM films WHERE tmdb_id = :id)")
                .param("id", tmdbId)
                .query(Boolean.class)
                .single();
    }

    public List<Integer> staleRatings(Duration maxAge, int limit) {
        return db.sql("""
                        SELECT tmdb_id FROM films
                        WHERE rating_fetched_at < now() - make_interval(secs => :age)
                        ORDER BY rating_fetched_at
                        LIMIT :limit""")
                .param("age", (double) maxAge.toSeconds())
                .param("limit", limit)
                .query(Integer.class)
                .list();
    }

    public void saveRating(int tmdbId, double voteAverage) {
        db.sql("UPDATE films SET vote_average = :vote, rating_fetched_at = now() WHERE tmdb_id = :id")
                .param("vote", voteAverage)
                .param("id", tmdbId)
                .update();
    }

    // Oldest metadata first. Genres and keywords barely change, this is for TMDB's 6 month cache limit
    public List<Integer> staleMetadata(Duration maxAge, int limit) {
        return db.sql("""
                        SELECT tmdb_id FROM films
                        WHERE metadata_fetched_at < now() - make_interval(secs => :age)
                        ORDER BY metadata_fetched_at
                        LIMIT :limit""")
                .param("age", (double) maxAge.toSeconds())
                .param("limit", limit)
                .query(Integer.class)
                .list();
    }

    // Same idea as touchRating, for a film TMDB won't give back
    public void touchMetadata(int tmdbId) {
        db.sql("UPDATE films SET metadata_fetched_at = now() WHERE tmdb_id = :id")
                .param("id", tmdbId)
                .update();
    }

    // Keeps the old rating until next cycle
    public void touchRating(int tmdbId) {
        db.sql("UPDATE films SET rating_fetched_at = now() WHERE tmdb_id = :id")
                .param("id", tmdbId)
                .update();
    }

    // Remembered so the same title isn't searched again
    public void saveFailed(String title, int year) {
        saveRule(title, year, null, MatchRule.FAILED, false);
    }

    // Gave up because TMDB kept erroring. Shown as FAILED, but the daily run queues it again
    public void saveErrored(String title, int year) {
        saveRule(title, year, null, MatchRule.FAILED, true);
    }

    private void saveRule(String title, int year, Integer tmdbId, MatchRule rule) {
        saveRule(title, year, tmdbId, rule, false);
    }

    private void saveRule(String title, int year, Integer tmdbId, MatchRule rule, boolean errored) {
        db.sql("""
                        INSERT INTO title_matches (title, year, tmdb_id, rule, errored)
                        VALUES (:title, :year, :id, :rule, :errored)
                        ON CONFLICT (title, year) DO UPDATE SET
                            tmdb_id = EXCLUDED.tmdb_id, rule = EXCLUDED.rule, errored = EXCLUDED.errored,
                            matched_at = now()""")
                .param("title", title)
                .param("year", year)
                .param("id", tmdbId)
                .param("rule", rule.name())
                .param("errored", errored)
                .update();
    }

    // TMDB sends "" or null for unreleased films
    private static LocalDate releaseDate(String value) {
        if (value == null) return null;
        try {
            return LocalDate.parse(value);
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
