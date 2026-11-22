package com.efang.tonightsreel.repository;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.core.MemberFilm;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class MemberRepositoryTest {

    private static final MemberFilm SNATCH = new MemberFilm("Snatch", 2000, LocalDate.of(2024, 10, 22), null, false);
    private static final MemberFilm SUZUME = new MemberFilm("Suzume", 2022, LocalDate.of(2024, 11, 1), null, false);
    private static final MemberFilm GODFATHER = new MemberFilm("The Godfather", 1972, null, 4.5, true);
    private static final byte[] NO_TOKEN = new byte[32];
    private static final MemberFilm WATCHED_ONLY = new MemberFilm("Heat", 1995, null, null, true);

    @Autowired
    MemberRepository members;

    @Autowired
    FetchQueueRepository queue;

    @Autowired
    JdbcClient db;

    @Test
    void filmsRoundTrip() {
        UUID member = members.create(NO_TOKEN);

        members.replaceFilms(member, List.of(SNATCH, GODFATHER, WATCHED_ONLY));

        // films() orders by title
        assertEquals(List.of(WATCHED_ONLY, SNATCH, GODFATHER), members.films(member));
    }

    // Every export is a full snapshot, so a re-upload replaces rather than merges
    @Test
    void reuploadReplacesTheFilms() {
        UUID member = members.create(NO_TOKEN);
        members.replaceFilms(member, List.of(SNATCH));

        members.replaceFilms(member, List.of(SUZUME));

        assertEquals(List.of(SUZUME), members.films(member));
    }

    @Test
    void existsOnlyForCreatedMembers() {
        assertTrue(members.exists(members.create(NO_TOKEN)));
        assertFalse(members.exists(UUID.randomUUID()));
    }

    @Test
    void editTokenHashRoundTrips() {
        byte[] hash = {1, 2, 3};

        assertArrayEquals(hash, members.editTokenHash(members.create(hash)).orElseThrow());
        assertTrue(members.editTokenHash(UUID.randomUUID()).isEmpty());
    }

    // Snatch is already in the catalog; Heat is watched-only so needs nothing from TMDB
    @Test
    void queuesOnlyUnmatchedFilmsThatNeedTmdb() {
        db.sql("INSERT INTO films (tmdb_id, title, metadata_fetched_at, rating_fetched_at) VALUES (107, 'Snatch', now(), now())").update();
        db.sql("INSERT INTO title_matches (title, year, tmdb_id, rule) VALUES ('Snatch', 2000, 107, 'EXACT')").update();
        UUID member = members.create(NO_TOKEN);
        members.replaceFilms(member, List.of(SNATCH, SUZUME, GODFATHER, WATCHED_ONLY));

        assertEquals(2, queue.enqueueUnmatched(member));
        assertEquals(List.of("Suzume", "The Godfather"), queuedTitles());
    }

    // Two members with the same film: one queue row, but both see it as waiting
    @Test
    void sharedFilmIsQueuedOnce() {
        UUID first = members.create(NO_TOKEN);
        UUID second = members.create(NO_TOKEN);
        members.replaceFilms(first, List.of(SUZUME));
        members.replaceFilms(second, List.of(SUZUME));

        assertEquals(1, queue.enqueueUnmatched(first));
        assertEquals(1, queue.enqueueUnmatched(second));
        assertEquals(List.of("Suzume"), queuedTitles());
    }

    private List<String> queuedTitles() {
        return db.sql("SELECT title FROM film_fetch_queue ORDER BY title").query(String.class).list();
    }
}