package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.TestcontainersConfig;
import com.efang.tonightsreel.Zips;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.util.List;

import static com.efang.tonightsreel.Zips.WATCHLIST_HEADER;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// The filter is wired in front of the real endpoint
@SpringBootTest(properties = "uploads.per-ip.limit=1")
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
@Transactional
class UploadRateLimitTest {

    private static final byte[] EXPORT = Zips.of("watchlist.csv", WATCHLIST_HEADER + "2024-01-01,Heat,1995,https://boxd.it/a\n");

    @Autowired
    MockMvc mvc;

    @Test
    void secondUploadFromOneAddressIs429() throws Exception {
        mvc.perform(upload("9.9.9.9")).andExpect(status().isCreated());

        mvc.perform(upload("9.9.9.9"))
                .andExpect(status().isTooManyRequests())
                .andExpect(header().exists("Retry-After"))
                .andExpect(jsonPath("$.detail").value("Too many uploads from this address, try again later"));
        mvc.perform(upload("8.8.8.8")).andExpect(status().isCreated());
    }

    // Spring still routes these to the upload endpoint, so they must share the same allowance
    @Test
    void pathVariationsCannotDodgeTheLimit() throws Exception {
        mvc.perform(upload("7.7.7.7")).andExpect(status().isCreated());

        for (String path : List.of("/api/members;x=1", "/api/%6Dembers", "/api/members%3Bx")) {
            int code = mvc.perform(upload("7.7.7.7", URI.create(path))).andReturn().getResponse().getStatus();
            assertTrue(code == 429 || code == 404 || code == 400, path + " gave " + code);
        }
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(String ip) {
        return upload(ip, URI.create("/api/members"));
    }

    private org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder upload(String ip, URI uri) {
        var request = multipart(uri).file(new MockMultipartFile("export", "e.zip", "application/zip", EXPORT));
        request.with(r -> {
            r.setRemoteAddr(ip);
            return r;
        });
        return request;
    }
}
