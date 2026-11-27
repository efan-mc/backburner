package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.Zips;
import com.efang.tonightsreel.service.FilmsQueued;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static com.efang.tonightsreel.Zips.WATCHLIST_HEADER;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

// Uploads tell the worker straight away, so a new list doesn't wait for a poll that's asleep
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
@RecordApplicationEvents
class FilmsQueuedEventTest {

    private static final byte[] EXPORT = Zips.of("watchlist.csv", WATCHLIST_HEADER + "2024-01-01,Heat,1995,https://boxd.it/a\n");

    @Autowired
    MockMvc mvc;

    @Autowired
    ApplicationEvents events;

    @Test
    void uploadAndReuploadWakeTheWorker() throws Exception {
        String body = mvc.perform(multipart("/api/members").file(file())).andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        assertEquals(1, events.stream(FilmsQueued.class).count());

        mvc.perform(multipart(HttpMethod.PUT, "/api/members/{m}/export", (Object) JsonPath.read(body, "$.memberId"))
                        .file(file())
                        .header("Authorization", "Bearer " + JsonPath.read(body, "$.editToken")))
                .andExpect(status().isOk());
        assertEquals(2, events.stream(FilmsQueued.class).count());
    }

    // A rejected upload queues nothing, so nothing to wake for
    @Test
    void failedUploadDoesNotWake() throws Exception {
        mvc.perform(multipart("/api/members").file(new MockMultipartFile("export", "e.zip", "application/zip", new byte[]{1, 2})))
                .andExpect(status().isBadRequest());
        assertEquals(0, events.stream(FilmsQueued.class).count());
    }

    private static MockMultipartFile file() {
        return new MockMultipartFile("export", "e.zip", "application/zip", EXPORT);
    }
}
