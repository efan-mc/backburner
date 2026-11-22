package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.Zips;
import com.efang.tonightsreel.core.MemberFilm;
import com.efang.tonightsreel.repository.MemberRepository;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

import static com.efang.tonightsreel.Zips.RATINGS_HEADER;
import static com.efang.tonightsreel.Zips.WATCHLIST_HEADER;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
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

    // null token sends no header
    private ResultActions reupload(UUID member, String token, byte[] zip) throws Exception {
        MockMultipartHttpServletRequestBuilder request = multipart(HttpMethod.PUT, "/api/members/{member}/export", member)
                .file(new MockMultipartFile("export", "export.zip", "application/zip", zip));
        if (token != null) request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        return mvc.perform(request);
    }

    private record Created(UUID id, String token) {}

    private Created createMember() throws Exception {
        String body = upload(EXPORT).andReturn().getResponse().getContentAsString();
        return new Created(UUID.fromString(JsonPath.read(body, "$.memberId")), JsonPath.read(body, "$.editToken"));
    }

    @Test
    void uploadCreatesAMember() throws Exception {
        upload(EXPORT)
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", startsWith("/api/members/")))
                .andExpect(jsonPath("$.watchlist").value(2))
                .andExpect(jsonPath("$.rated").value(1))
                .andExpect(jsonPath("$.queued").value(3))
                .andExpect(jsonPath("$.editToken").isNotEmpty())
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
        Created member = createMember();
        byte[] newer = Zips.of("watchlist.csv", WATCHLIST_HEADER + "2025-01-01,Heat,1995,https://boxd.it/d\n");

        reupload(member.id(), member.token(), newer)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.watchlist").value(1))
                // doesNotExist() passes on null so check the raw body
                .andExpect(content().string(not(containsString("editToken"))));

        assertEquals(List.of("Heat"), members.films(member.id()).stream().map(MemberFilm::title).toList());
    }

    // Validate-then-swap: a broken second upload must not cost the member their first one
    @Test
    void failedReuploadKeepsTheOldFilms() throws Exception {
        Created member = createMember();
        List<MemberFilm> before = members.films(member.id());

        reupload(member.id(), member.token(), Zips.of("ratings.csv", RATINGS_HEADER)).andExpect(status().isBadRequest());

        assertEquals(before, members.films(member.id()));
    }

    // Share link alone can't overwrite the list
    @Test
    void reuploadNeedsTheEditToken() throws Exception {
        Created member = createMember();
        List<MemberFilm> before = members.films(member.id());

        reupload(member.id(), null, EXPORT).andExpect(status().isForbidden());
        reupload(member.id(), "not-the-token", EXPORT).andExpect(status().isForbidden());

        assertEquals(before, members.films(member.id()));
    }

    @Test
    void reuploadForUnknownMemberIs404() throws Exception {
        reupload(UUID.randomUUID(), "any-token", EXPORT).andExpect(status().isNotFound());
    }
}
