package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.Zips;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.repository.MemberRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static com.efang.tonightsreel.Zips.RATINGS_HEADER;
import static com.efang.tonightsreel.Zips.WATCHLIST_HEADER;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class MemberControllerTest {

    private static final byte[] EXPORT = Zips.of(
            "watchlist.csv", WATCHLIST_HEADER
                    + "2024-10-22,Suzume,2022,https://boxd.it/a\n"
                    + "2024-11-18,Snatch,2000,https://boxd.it/b\n",
            "ratings.csv", RATINGS_HEADER + "2024-10-21,The Godfather,1972,https://boxd.it/c,4.5\n");

    @Autowired
    MockMvc mvc;

    @Autowired
    MemberRepository members;

    private ResultActions upload(byte[] zip) throws Exception {
        return mvc.perform(multipart("/api/members").file(new MockMultipartFile("export", "export.zip", "application/zip", zip)));
    }

    private ResultActions reupload(UUID member, byte[] zip) throws Exception {
        return mvc.perform(multipart(HttpMethod.PUT, "/api/members/{member}/export", member)
                .file(new MockMultipartFile("export", "export.zip", "application/zip", zip)));
    }

    private UUID createMember() throws Exception {
        String location = upload(EXPORT).andReturn().getResponse().getHeader("Location");
        return UUID.fromString(location.substring(location.lastIndexOf('/') + 1));
    }

    @Test
    void uploadCreatesAMember() throws Exception {
        upload(EXPORT)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/members/")))
                .andExpect(jsonPath("$.watchlist").value(2))
                .andExpect(jsonPath("$.rated").value(1))
                .andExpect(jsonPath("$.queued").value(3))
                .andExpect(jsonPath("$.missingFiles[0]").value("watched.csv"));
    }

    // Bad rows are counted and shown, never silently dropped
    @Test
    void skippedRowsAreReported() throws Exception {
        byte[] zip = Zips.of("watchlist.csv", WATCHLIST_HEADER
                + "2024-10-22,Suzume,2022,https://boxd.it/a\n"
                + "2024-10-22,Mystery Film,,https://boxd.it/x\n");

        upload(zip)
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.skippedRows").value(1))
                .andExpect(jsonPath("$.skipped[0]").value(startsWith("watchlist.csv row 2")));
    }

    @Test
    void invalidExportIsAProblem400() throws Exception {
        upload("not a zip".getBytes())
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.detail").value(containsString("isn't a zip")));
    }

    @Test
    void missingExportPartIs400() throws Exception {
        mvc.perform(multipart("/api/members"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reuploadReplacesTheFilms() throws Exception {
        UUID member = createMember();
        byte[] newer = Zips.of("watchlist.csv", WATCHLIST_HEADER + "2025-01-01,Heat,1995,https://boxd.it/d\n");

        reupload(member, newer)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.watchlist").value(1));

        assertEquals(List.of("Heat"), members.films(member).stream().map(MemberFilm::title).toList());
    }

    // Validate-then-swap: a broken second upload must not cost the member their first one
    @Test
    void failedReuploadKeepsTheOldFilms() throws Exception {
        UUID member = createMember();
        List<MemberFilm> before = members.films(member);

        reupload(member, Zips.of("ratings.csv", RATINGS_HEADER)).andExpect(status().isBadRequest());

        assertEquals(before, members.films(member));
    }

    @Test
    void reuploadForUnknownMemberIs404() throws Exception {
        reupload(UUID.randomUUID(), EXPORT).andExpect(status().isNotFound());
    }
}
