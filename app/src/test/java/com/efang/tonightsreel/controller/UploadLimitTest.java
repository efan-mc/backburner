package com.efang.tonightsreel.controller;

import com.efang.tonightsreel.TestcontainersConfig;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;

/*
    Limits lowered so tests don't need 20MB or 5 uploads at once.
    0 permits means every upload is turned away
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.servlet.multipart.max-file-size=1KB", "uploads.max-concurrent=0"})
@Import(TestcontainersConfig.class)
class UploadLimitTest {

    @LocalServerPort
    int port;

    @Test
    void oversizedUploadIs413() throws Exception {
        assertEquals(413, post(new byte[4 * 1024]).statusCode());
    }

    @Test
    void busyServerIs503WithRetryAfter() throws Exception {
        HttpResponse<String> response = post(new byte[16]);

        assertEquals(503, response.statusCode());
        assertEquals("5", response.headers().firstValue("Retry-After").orElseThrow());
    }

    private HttpResponse<String> post(byte[] zip) throws Exception {
        String boundary = "----tonightsreel";
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        body.writeBytes(("--" + boundary + "\r\n"
                + "Content-Disposition: form-data; name=\"export\"; filename=\"export.zip\"\r\n"
                + "Content-Type: application/zip\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.writeBytes(zip);
        body.writeBytes(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));

        HttpRequest request = HttpRequest.newBuilder(URI.create("http://localhost:" + port + "/api/members"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
                .build();
        return HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
    }
}
