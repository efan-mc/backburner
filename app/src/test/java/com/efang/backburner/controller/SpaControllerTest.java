package com.efang.backburner.controller;

import com.efang.backburner.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

// A refresh or a shared link on /m/... has to land on the page, which then routes itself
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestcontainersConfig.class)
class SpaControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void memberPagesForwardToTheApp() throws Exception {
        mvc.perform(get("/m/2019ef62-04af-41bc-b429-6dfeffc19b5d")).andExpect(forwardedUrl("/index.html"));
        mvc.perform(get("/m/2019ef62-04af-41bc-b429-6dfeffc19b5d/anything")).andExpect(forwardedUrl("/index.html"));
    }

    // The API keeps its own 404s
    @Test
    void apiIsNotForwarded() throws Exception {
        mvc.perform(get("/api/members/nope/jobs")).andExpect(status().isBadRequest());
    }
}
