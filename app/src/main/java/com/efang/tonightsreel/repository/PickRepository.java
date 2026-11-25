package com.efang.tonightsreel.repository;

import com.efang.tonightsreel.core.FilmDetails;
import com.efang.tonightsreel.core.Rated;
import com.efang.tonightsreel.core.WatchlistEntry;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
/*
    Reads one member's films joined to the catalogue
    member_films -> title_matches -> films
 */
@Repository
public class PickRepository {

    // The catalogue columns the model scored on
    private static final String DETAILS = "f.tmdb_id, f.release_date, f.vote_average, f.genres, f.keywords, f.directors";

    private static final String MATCHED = """
            FROM member_films mf
            JOIN title_matches tm ON tm.title = mf.title AND tm.year = mf.year
            JOIN films f ON f.tmdb_id = tm.tmdb_id
            WHERE mf.member_id = :member""";

    // Everything the page shows about a film
    public record FilmInfo(int tmdbId, String title, Integer year, Integer runtimeMinutes, List<String> directors,
                           List<String> cast, String tagline, String overview, List<String> genres,
                           String posterPath, String backdropPath, double voteAverage) {}

    // DB connection
    private final JdbcClient db;

    public PickRepository(JdbcClient db) {
        this.db = db;
    }

    /*
        Watchlist films that matched and aren't watched yet.
        Two Letterboxd spellings can match one film, so it's one row per film with the earliest date added.
        Rated counts as watched, an export without watched.csv still knows you've seen what you rated
     */
    public List<WatchlistEntry> watchlist(UUID member) {
        return db.sql("SELECT " + DETAILS + ", min(mf.date_added) AS date_added " + MATCHED + """
                          AND mf.on_watchlist
                          AND NOT EXISTS (SELECT 1 FROM member_films seen
                                          JOIN title_matches stm ON stm.title = seen.title AND stm.year = seen.year
                                          WHERE seen.member_id = :member AND stm.tmdb_id = f.tmdb_id
                                            AND (seen.watched OR seen.rating IS NOT NULL))
                        GROUP BY f.tmdb_id""")
                .param("member", member)
                .query((rs, row) -> new WatchlistEntry(details(rs), rs.getObject("date_added", LocalDate.class)))
                .list();
    }

    // Rated films that matched, based on taste profile
    public List<Rated> rated(UUID member) {
        return db.sql("SELECT " + DETAILS + ", avg(mf.rating) AS rating " + MATCHED + """
                          AND mf.rating IS NOT NULL
                        GROUP BY f.tmdb_id""")
                .param("member", member)
                .query((rs, row) -> new Rated(details(rs), rs.getDouble("rating")))
                .list();
    }

    // One round trip for the whole hand
    public Map<Integer, FilmInfo> info(Collection<Integer> tmdbIds) {
        if (tmdbIds.isEmpty()) return Map.of();
        return db.sql("""
                        SELECT tmdb_id, title, release_date, runtime_minutes, directors, top_cast, tagline, overview,
                               genres, poster_path, backdrop_path, vote_average
                        FROM films WHERE tmdb_id = ANY(:ids)""")
                .param("ids", tmdbIds.toArray(Integer[]::new))
                .query((rs, row) -> {
                    LocalDate released = rs.getObject("release_date", LocalDate.class);
                    return new FilmInfo(rs.getInt("tmdb_id"), rs.getString("title"),
                            released == null ? null : released.getYear(),
                            rs.getObject("runtime_minutes", Integer.class),
                            strings(rs.getArray("directors")), strings(rs.getArray("top_cast")),
                            rs.getString("tagline"), rs.getString("overview"), strings(rs.getArray("genres")),
                            rs.getString("poster_path"), rs.getString("backdrop_path"), rs.getDouble("vote_average"));
                })
                .list().stream()
                .collect(Collectors.toMap(FilmInfo::tmdbId, Function.identity()));
    }

    public record ListCounts(int watchlist, int rated, int matched) {}

    public record Unmatched(String title, int year) {}

    // matched counts watchlist films only, so it reads as "x of your watchlist"
    public ListCounts counts(UUID member) {
        return db.sql("""
                        SELECT count(*) FILTER (WHERE mf.on_watchlist) AS watchlist,
                               count(*) FILTER (WHERE mf.rating IS NOT NULL) AS rated,
                               count(*) FILTER (WHERE mf.on_watchlist AND tm.tmdb_id IS NOT NULL) AS matched
                        FROM member_films mf
                        LEFT JOIN title_matches tm ON tm.title = mf.title AND tm.year = mf.year
                        WHERE mf.member_id = :member""")
                .param("member", member)
                .query((rs, row) -> new ListCounts(rs.getInt("watchlist"), rs.getInt("rated"), rs.getInt("matched")))
                .single();
    }

    // Films TMDB couldn't place, for the "couldn't match these" list
    public List<Unmatched> unmatched(UUID member, int limit) {
        return db.sql("""
                        SELECT mf.title, mf.year
                        FROM member_films mf
                        JOIN title_matches tm ON tm.title = mf.title AND tm.year = mf.year
                        WHERE mf.member_id = :member AND tm.rule = 'FAILED'
                          AND (mf.on_watchlist OR mf.rating IS NOT NULL)
                        ORDER BY mf.title, mf.year
                        LIMIT :limit""")
                .param("member", member)
                .param("limit", limit)
                .query((rs, row) -> new Unmatched(rs.getString("title"), rs.getInt("year")))
                .list();
    }

    private static FilmDetails details(ResultSet rs) throws SQLException {
        LocalDate released = rs.getObject("release_date", LocalDate.class);
        return new FilmDetails(rs.getInt("tmdb_id"), released == null ? null : released.toString(),
                rs.getDouble("vote_average"), strings(rs.getArray("genres")),
                strings(rs.getArray("keywords")), strings(rs.getArray("directors")));
    }

    private static List<String> strings(Array array) throws SQLException {
        return array == null ? List.of() : Arrays.asList((String[]) array.getArray());
    }
}
