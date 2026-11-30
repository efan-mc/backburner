package com.efang.backburner.controller;

import com.efang.backburner.TestcontainersConfig;
import com.efang.backburner.Zips;
import com.efang.backburner.core.FilmDetails;
import com.efang.backburner.core.MatchRule;
import com.efang.backburner.core.TmdbFilm;
import com.efang.backburner.repository.FilmRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static com.efang.backburner.Zips.RATINGS_HEADER;
import static com.efang.backburner.Zips.WATCHLIST_HEADER;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/*
    A member with four unwatched matched films, one watched, one TMDB couldn't place, and four ratings
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class PicksControllerTest {

    private static final byte[] EXPORT = Zips.of(
            "watchlist.csv", WATCHLIST_HEADER
                    + "2024-01-01,Heat,1995,https://boxd.it/a\n"
                    + "2023-01-01,Snatch,2000,https://boxd.it/b\n"
                    + "2020-01-01,Thief,1981,https://boxd.it/c\n"
                    + "2025-01-01,Drive,2011,https://boxd.it/d\n"
                    + "2022-01-01,Zzqx Not A Film,1999,https://boxd.it/e\n"
                    + "2021-01-01,Seen One,2001,https://boxd.it/f\n",
            "ratings.csv", RATINGS_HEADER
                    + "2024-02-01,Collateral,2004,https://boxd.it/g,4.5\n"
                    + "2024-02-02,Manhunter,1986,https://boxd.it/h,3.0\n"
                    + "2024-02-03,Lock Stock,1998,https://boxd.it/i,5.0\n"
                    + "2024-02-04,Ronin,1998,https://boxd.it/j,2.0\n",
            "watched.csv", WATCHLIST_HEADER + "2024-03-01,Seen One,2001,https://boxd.it/f\n");

    @Autowired
    MockMvc mvc;

    @Autowired
    FilmRepository films;

    @Autowired
    JdbcClient db;

    private UUID member;
    private String token;

    @BeforeEach
    void setUp() throws Exception {
        String body = mvc.perform(multipart("/api/members")
                        .file(new MockMultipartFile("export", "export.zip", "application/zip", EXPORT)))
                .andReturn().getResponse().getContentAsString();
        member = UUID.fromString(JsonPath.read(body, "$.memberId"));
        token = JsonPath.read(body, "$.editToken");

        match("Heat", 1995, 949, 8.0, List.of("Crime"), List.of("heist"), "Michael Mann");
        match("Snatch", 2000, 107, 7.8, List.of("Crime", "Comedy"), List.of("heist", "diamond"), "Guy Ritchie");
        match("Thief", 1981, 11524, 7.2, List.of("Crime"), List.of("safecracker"), "Michael Mann");
        match("Drive", 2011, 64690, 7.5, List.of("Drama"), List.of("getaway"), "Nicolas Winding Refn");
        match("Seen One", 2001, 5, 6.0, List.of("Drama"), List.of(), "Someone");
        films.saveFailed("Zzqx Not A Film", 1999);
        // Crime on three rated films, Mann on only two, so only Crime can reach the taste panel
        match("Collateral", 2004, 1949, 7.5, List.of("Crime"), List.of(), "Michael Mann");
        match("Manhunter", 1986, 11454, 6.8, List.of("Crime"), List.of(), "Michael Mann");
        match("Lock Stock", 1998, 100, 7.5, List.of("Crime"), List.of(), "Guy Ritchie");
        match("Ronin", 1998, 8195, 7.0, List.of("Action"), List.of("solo"), "John Frankenheimer");
    }

    @Test
    void picksAreTheUnwatchedMatchedWatchlist() throws Exception {
        String body = mvc.perform(get("/api/members/{m}/picks", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.mode").value("tonight"))
                .andExpect(jsonPath("$.cards[*].title").value(containsInAnyOrder("Heat", "Snatch", "Thief", "Drive")))
                .andReturn().getResponse().getContentAsString();

        // The card carries everything the page shows
        Map<String, Object> heat = card(body, 949);
        assertEquals("Heat", heat.get("title"));
        assertEquals(1995, heat.get("year"));
        assertEquals(170, heat.get("runtimeMinutes"));
        assertEquals("Michael Mann", heat.get("director"));
        assertEquals(List.of("Al Pacino", "Robert De Niro"), heat.get("cast"));
        assertEquals("/heat.jpg", heat.get("posterPath"));
        assertEquals("/heat-wide.jpg", heat.get("backdropPath"));
        assertEquals("2024-01-01", heat.get("dateAdded"));
        assertEquals(8.0, ((Number) heat.get("tmdbRating")).doubleValue(), 1e-9);
    }

    // crowd + taste = predicted, and the three bars add up to taste
    @Test
    void cardNumbersAddUp() throws Exception {
        String body = mvc.perform(get("/api/members/{m}/picks", member)).andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> cards = JsonPath.read(body, "$.cards");
        for (Map<String, Object> c : cards) {
            double crowd = num(c.get("crowd")), taste = num(c.get("taste")), predicted = num(c.get("predicted"));
            assertEquals(predicted, crowd + taste, 0.002);
            List<Map<String, Object>> namespaces = (List<Map<String, Object>>) c.get("namespaces");
            assertEquals(List.of("GENRE", "KEYWORD", "DIRECTOR"), namespaces.stream().map(n -> n.get("namespace")).toList());
            assertEquals(taste, namespaces.stream().mapToDouble(n -> num(n.get("value"))).sum(), 0.004);
        }
    }

    // Four ratings is under MIN_VOTED, so the crowd line is the prior 3.625 + (tmdb - 7.2) / 2.
    // A 10 on TMDB puts Heat's crowd line at 5.025 before taste adds anything
    @Test
    void cardNeverShowsMoreThanFiveStars() throws Exception {
        db.sql("UPDATE films SET vote_average = 10 WHERE tmdb_id = 949").update();

        String body = mvc.perform(get("/api/members/{m}/picks", member)).andReturn().getResponse().getContentAsString();

        Map<String, Object> heat = card(body, 949);
        assertEquals(5.0, num(heat.get("predicted")), 1e-9);
        assertEquals(5.0, num(heat.get("crowd")), 1e-9);
        assertEquals(0.0, num(heat.get("taste")), 1e-9);
    }

    @Test
    void backlogIsTheOldestQuarter() throws Exception {
        mvc.perform(get("/api/members/{m}/picks", member).param("mode", "backlog"))
                .andExpect(jsonPath("$.mode").value("backlog"))
                .andExpect(jsonPath("$.cards[*].title").value(containsInAnyOrder("Thief")));
    }

    @Test
    void excludedFilmsStayOutAndASharedPickComesFirst() throws Exception {
        mvc.perform(get("/api/members/{m}/picks", member).param("exclude", "949,107"))
                .andExpect(jsonPath("$.cards[*].title").value(containsInAnyOrder("Thief", "Drive")));

        for (int i = 0; i < 10; i++) {
            mvc.perform(get("/api/members/{m}/picks", member).param("film", "64690"))
                    .andExpect(jsonPath("$.cards[0].title").value("Drive"))
                    .andExpect(jsonPath("$.cards.length()").value(4));
        }
    }

    @Test
    void everyFilmExcludedIsAnEmptyHandNotAnError() throws Exception {
        mvc.perform(get("/api/members/{m}/picks", member).param("exclude", "949,107,11524,64690"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.cards.length()").value(0));
    }

    @Test
    void badRequestsAreProblems() throws Exception {
        mvc.perform(get("/api/members/{m}/picks", member).param("mode", "sideways"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.detail").value("mode must be tonight or backlog"));
        mvc.perform(get("/api/members/{m}/picks", member).param("exclude", "heat"))
                .andExpect(status().isBadRequest());
        String tooMany = String.join(",", java.util.stream.IntStream.range(0, 501).mapToObj(String::valueOf).toList());
        mvc.perform(get("/api/members/{m}/picks", member).param("exclude", tooMany))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/members/{m}/picks", UUID.randomUUID()))
                .andExpect(status().isNotFound());
    }

    // Upper case works too, people type URLs
    @Test
    void modeIgnoresCase() throws Exception {
        mvc.perform(get("/api/members/{m}/picks", member).param("mode", "BACKLOG"))
                .andExpect(jsonPath("$.mode").value("backlog"));
    }

    @Test
    void noRatingsIsColdStart() throws Exception {
        String body = mvc.perform(multipart("/api/members").file(new MockMultipartFile("export", "e.zip", "application/zip",
                        Zips.of("watchlist.csv", WATCHLIST_HEADER + "2024-01-01,Heat,1995,https://boxd.it/a\n"))))
                .andReturn().getResponse().getContentAsString();

        mvc.perform(get("/api/members/{m}/picks", (Object) JsonPath.read(body, "$.memberId")))
                .andExpect(jsonPath("$.signal").value("COLD_START"))
                .andExpect(jsonPath("$.cards[0].title").value("Heat"));
    }

    // Visiting pushes back the 30 day purge
    @Test
    void picksAndProfileCountAsAVisit() throws Exception {
        ageLastSeen();
        mvc.perform(get("/api/members/{m}/picks", member));
        assertFalse(lastSeenIsOld());

        ageLastSeen();
        mvc.perform(get("/api/members/{m}/profile", member));
        assertFalse(lastSeenIsOld());
    }

    @Test
    void seenNeedsTheEditToken() throws Exception {
        mvc.perform(post("/api/members/{m}/films/{f}/seen", member, 949)).andExpect(status().isForbidden());
        mvc.perform(post("/api/members/{m}/films/{f}/seen", member, 949).header(HttpHeaders.AUTHORIZATION, "Bearer nope"))
                .andExpect(status().isForbidden());

        mvc.perform(get("/api/members/{m}/picks", member)).andExpect(jsonPath("$.cards[*].title", hasItem("Heat")));
    }

    @Test
    void seenFilmLeavesThePicksAndRepeatsAreFine() throws Exception {
        for (int i = 0; i < 2; i++) {
            mvc.perform(post("/api/members/{m}/films/{f}/seen", member, 949).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isNoContent());
        }

        mvc.perform(get("/api/members/{m}/picks", member))
                .andExpect(jsonPath("$.cards[*].title", not(hasItem("Heat"))));
    }

    @Test
    void seenForAFilmNotOnTheListOrNoMemberIs404() throws Exception {
        mvc.perform(post("/api/members/{m}/films/{f}/seen", member, 123456).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());
        mvc.perform(post("/api/members/{m}/films/{f}/seen", UUID.randomUUID(), 949).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isNotFound());
    }

    @Test
    void profileCountsTheListAndShowsWhatCouldNotBeMatched() throws Exception {
        mvc.perform(get("/api/members/{m}/profile", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.watchlist").value(6))
                .andExpect(jsonPath("$.rated").value(4))
                .andExpect(jsonPath("$.matched").value(5))
                .andExpect(jsonPath("$.unmatched[0].title").value("Zzqx Not A Film"))
                .andExpect(jsonPath("$.unmatched[0].year").value(1999))
                .andExpect(jsonPath("$.unmatched.length()").value(1));
    }

    // Crime is on three rated films so it can headline, Mann is on two so it can't
    @Test
    void tastePanelOnlyShowsTagsWithEnoughFilms() throws Exception {
        String body = mvc.perform(get("/api/members/{m}/profile", member)).andReturn().getResponse().getContentAsString();

        List<String> higher = JsonPath.read(body, "$.higher[*].tag");
        List<String> lower = JsonPath.read(body, "$.lower[*].tag");
        Set<String> shown = new HashSet<>(higher);
        shown.addAll(lower);
        assertTrue(higher.contains("Crime"), "higher " + higher);
        assertFalse(shown.contains("Michael Mann"));
        assertFalse(shown.contains("solo"));
        mvc.perform(get("/api/members/{m}/profile", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    // Heat is lifted by Crime: the evidence is the Crime films rated above average, never the 3.0 or 2.0 ones
    @Test
    void becauseYouRatedCitesFilmsYouRatedUp() throws Exception {
        String body = mvc.perform(get("/api/members/{m}/picks", member)).andReturn().getResponse().getContentAsString();

        List<Map<String, Object>> because = (List<Map<String, Object>>) card(body, 949).get("becauseYouRated");
        List<Object> titles = because.stream().map(b -> b.get("title")).toList();
        assertFalse(because.isEmpty());
        assertTrue(titles.stream().allMatch(t -> t.equals("Collateral") || t.equals("Lock Stock")), titles.toString());
        Map<String, Object> first = because.get(0);
        assertTrue(((Number) first.get("rating")).doubleValue() >= 4.5);
        assertTrue(((List<?>) first.get("tags")).contains("Crime"));
        assertNotNull(first.get("year"));
    }

    // Co-directors both get credit, the Safdies are two people
    @Test
    void coDirectorsAreJoined() throws Exception {
        match("Drive", 2011, 64690, 7.5, List.of("Drama"), List.of("getaway"), List.of("Josh Safdie", "Benny Safdie"));

        String body = mvc.perform(get("/api/members/{m}/picks", member)).andReturn().getResponse().getContentAsString();

        assertEquals("Josh Safdie & Benny Safdie", card(body, 64690).get("director"));
    }

    // Another member's films never show on this member's matching screen
    @Test
    void postersAreOnlyThisMembersFilms() throws Exception {
        mvc.perform(multipart("/api/members").file(new MockMultipartFile("export", "o.zip", "application/zip",
                Zips.of("watchlist.csv", WATCHLIST_HEADER + "2024-01-01,Someone Else's Film,2010,https://boxd.it/z\n"))));
        match("Someone Else's Film", 2010, 777, 7.0, List.of("Drama"), List.of(), "Nobody");

        String body = mvc.perform(get("/api/members/{m}/jobs", member)).andReturn().getResponse().getContentAsString();

        List<String> posters = JsonPath.read(body, "$.posters");
        assertFalse(posters.contains("/someone-else's-film.jpg"), posters.toString());
    }

    @Test
    void jobsCarryPostersOfMatchedFilms() throws Exception {
        String body = mvc.perform(get("/api/members/{m}/jobs", member))
                .andExpect(jsonPath("$.done").value(true))
                .andReturn().getResponse().getContentAsString();

        List<String> posters = JsonPath.read(body, "$.posters");
        assertTrue(posters.containsAll(List.of("/heat.jpg", "/snatch.jpg", "/thief.jpg")), posters.toString());
        assertTrue(posters.size() <= 20);
        assertEquals(posters.size(), new HashSet<>(posters).size());
    }

    private void match(String title, int year, int id, double vote, List<String> genres, List<String> keywords,
                       String director) {
        match(title, year, id, vote, genres, keywords, List.of(director));
    }

    private void match(String title, int year, int id, double vote, List<String> genres, List<String> keywords,
                       List<String> directors) {
        String slug = title.toLowerCase().replace(' ', '-');
        films.saveMatch(title, year, new TmdbFilm(
                new FilmDetails(id, year + "-06-01", vote, genres, keywords, directors),
                title, title.equals("Heat") ? 170 : 100, "/" + slug + ".jpg", "/" + slug + "-wide.jpg",
                "About " + title + ".", null,
                title.equals("Heat") ? List.of("Al Pacino", "Robert De Niro") : List.of()), MatchRule.EXACT);
    }

    private static Map<String, Object> card(String body, int tmdbId) {
        List<Map<String, Object>> cards = JsonPath.read(body, "$.cards[?(@.tmdbId == " + tmdbId + ")]");
        assertEquals(1, cards.size());
        return cards.get(0);
    }

    private static double num(Object o) {
        return ((Number) o).doubleValue();
    }

    private void ageLastSeen() {
        db.sql("UPDATE members SET last_seen_at = now() - interval '20 days' WHERE id = :m").param("m", member).update();
    }

    private boolean lastSeenIsOld() {
        return db.sql("SELECT last_seen_at < now() - interval '1 day' FROM members WHERE id = :m")
                .param("m", member).query(Boolean.class).single();
    }
}
