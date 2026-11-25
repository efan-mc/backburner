package com.efang.tonightsreel.repository;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.core.FilmDetails;
import com.efang.tonightsreel.core.MatchRule;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.core.Rated;
import com.efang.tonightsreel.core.TmdbFilm;
import com.efang.tonightsreel.core.WatchlistEntry;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@Import(TestcontainersConfig.class)
@Transactional
class PickRepositoryTest {

    @Autowired
    PickRepository picks;

    @Autowired
    MemberRepository members;

    @Autowired
    FilmRepository films;

    // Two Letterboxd spellings of one film are one entry, dated by whichever was added first
    @Test
    void twoSpellingsOfOneFilmAreOneWatchlistEntry() {
        UUID member = member(List.of(
                new MemberFilm("Lock, Stock and Two Smoking Barrels", 1998, LocalDate.of(2024, 5, 1), null, false),
                new MemberFilm("Lock Stock", 1998, LocalDate.of(2021, 5, 1), null, false)));
        save("Lock, Stock and Two Smoking Barrels", 1998, 100);
        save("Lock Stock", 1998, 100);

        List<WatchlistEntry> watchlist = picks.watchlist(member);

        assertEquals(1, watchlist.size());
        assertEquals(LocalDate.of(2021, 5, 1), watchlist.get(0).dateAdded());
    }

    // Watched under one spelling hides it under the other too
    @Test
    void watchedOrRatedUnderAnySpellingIsNotOnTheWatchlist() {
        UUID member = member(List.of(
                new MemberFilm("Heat", 1995, LocalDate.of(2024, 1, 1), null, false),
                new MemberFilm("Heat (1995)", 1995, null, null, true),
                new MemberFilm("Snatch", 2000, LocalDate.of(2024, 1, 1), null, false),
                new MemberFilm("Snatch.", 2000, null, 4.5, false)));
        save("Heat", 1995, 949);
        save("Heat (1995)", 1995, 949);
        save("Snatch", 2000, 107);
        save("Snatch.", 2000, 107);

        assertEquals(List.of(), picks.watchlist(member));
    }

    // "Seen it" on one film marks every spelling of it, so it can't come back under the other
    @Test
    void markSeenCoversEverySpelling() {
        UUID member = member(List.of(
                new MemberFilm("Heat", 1995, LocalDate.of(2024, 1, 1), null, false),
                new MemberFilm("Heat (1995)", 1995, LocalDate.of(2023, 1, 1), null, false)));
        save("Heat", 1995, 949);
        save("Heat (1995)", 1995, 949);

        assertEquals(2, members.markSeen(member, 949));
        assertEquals(List.of(), picks.watchlist(member));
    }

    // Rated twice under two spellings is one training film with the average rating
    @Test
    void ratedFilmsAverageAcrossSpellings() {
        UUID member = member(List.of(
                new MemberFilm("Heat", 1995, null, 5.0, true),
                new MemberFilm("Heat.", 1995, null, 4.0, true)));
        save("Heat", 1995, 949);
        save("Heat.", 1995, 949);

        List<Rated> rated = picks.rated(member);

        assertEquals(1, rated.size());
        assertEquals(4.5, rated.get(0).rating(), 1e-9);
        assertEquals(List.of("Crime"), rated.get(0).filmDetails().genres());
        assertEquals("1995-06-01", rated.get(0).filmDetails().releaseDate());
    }

    // An unreleased film has no date, and nothing breaks
    @Test
    void infoHandlesMissingDatesAndAnEmptyHand() {
        films.saveMatch("Unreleased", 2027, new TmdbFilm(new FilmDetails(7, null, 0, List.of(), List.of(), List.of()),
                "Unreleased", null, null, null, null, null, List.of()), MatchRule.EXACT);

        Map<Integer, PickRepository.FilmInfo> info = picks.info(List.of(7));

        assertNull(info.get(7).year());
        assertNull(info.get(7).runtimeMinutes());
        assertEquals(List.of(), info.get(7).directors());
        assertEquals(Map.of(), picks.info(List.of()));
    }

    private UUID member(List<MemberFilm> list) {
        UUID id = members.create(new byte[32]);
        members.replaceFilms(id, list);
        return id;
    }

    private void save(String title, int year, int tmdbId) {
        films.saveMatch(title, year, new TmdbFilm(new FilmDetails(tmdbId, "1995-06-01", 7.0, List.of("Crime"), List.of(), List.of()),
                title, 100, null, null, null, null, List.of()), MatchRule.EXACT);
    }
}