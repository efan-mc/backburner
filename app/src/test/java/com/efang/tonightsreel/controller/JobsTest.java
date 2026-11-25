package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.Zips;
import com.efang.tonightsreel.core.FilmDetails;
import com.efang.tonightsreel.core.MatchRule;
import com.efang.tonightsreel.core.TmdbFilm;
import com.efang.tonightsreel.repository.FilmRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static com.efang.tonightsreel.Zips.RATINGS_HEADER;
import static com.efang.tonightsreel.Zips.WATCHLIST_HEADER;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class JobsTest {

    // watched.csv has the same columns as the watchlist. Heat is watched-only so never needs TMDB
    private static final byte[] EXPORT = Zips.of(
            "watchlist.csv", WATCHLIST_HEADER
                    + "2024-10-22,Suzume,2022,https://boxd.it/a\n"
                    + "2024-11-18,Snatch,2000,https://boxd.it/b\n",
            "ratings.csv", RATINGS_HEADER + "2024-10-21,The Godfather,1972,https://boxd.it/c,4.5\n",
            "watched.csv", WATCHLIST_HEADER + "2024-09-01,Heat,1995,https://boxd.it/d\n");

    @Autowired
    MockMvc mvc;

    @Autowired
    FilmRepository films;

    @Test
    void freshUploadIsAllPending() throws Exception {
        UUID member = upload();

        mvc.perform(get("/api/members/{member}/jobs", member))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.total").value(3))
                .andExpect(jsonPath("$.matched").value(0))
                .andExpect(jsonPath("$.failed").value(0))
                .andExpect(jsonPath("$.pending").value(3))
                .andExpect(jsonPath("$.done").value(false));
    }

    @Test
    void countsMatchedAndFailed() throws Exception {
        UUID member = upload();
        films.saveMatch("Snatch", 2000, snatch(), MatchRule.EXACT);
        films.saveFailed("Suzume", 2022);

        mvc.perform(get("/api/members/{member}/jobs", member))
                .andExpect(jsonPath("$.matched").value(1))
                .andExpect(jsonPath("$.failed").value(1))
                .andExpect(jsonPath("$.pending").value(1))
                .andExpect(jsonPath("$.done").value(false));
    }

    @Test
    void doneWhenNothingIsPending() throws Exception {
        UUID member = upload();
        films.saveMatch("Snatch", 2000, snatch(), MatchRule.EXACT);
        films.saveFailed("Suzume", 2022);
        films.saveFailed("The Godfather", 1972);

        mvc.perform(get("/api/members/{member}/jobs", member))
                .andExpect(jsonPath("$.pending").value(0))
                .andExpect(jsonPath("$.done").value(true));
    }

    @Test
    void unknownMemberIs404() throws Exception {
        mvc.perform(get("/api/members/{member}/jobs", UUID.randomUUID())).andExpect(status().isNotFound());
    }

    private UUID upload() throws Exception {
        String body = mvc.perform(multipart("/api/members")
                        .file(new MockMultipartFile("export", "export.zip", "application/zip", EXPORT)))
                .andReturn().getResponse().getContentAsString();
        return UUID.fromString(JsonPath.read(body, "$.memberId"));
    }

    private static TmdbFilm snatch() {
        return new TmdbFilm(new FilmDetails(107, "2000-09-01", 7.8, List.of(), List.of(), List.of()), "Snatch", 103, null,
                null, null, null, List.of());
    }
}