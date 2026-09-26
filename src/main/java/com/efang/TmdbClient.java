package com.efang;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;

public class TmdbClient {
    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String token;
    private final Path cacheDir;

    private static final String BASE =
            "https://api.themoviedb.org/3";

    public TmdbClient(String token, Path cacheDir) {
        this.token = token;
        this.cacheDir = cacheDir;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        this.mapper = new ObjectMapper()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    record SearchResponse(@JsonProperty("results") List<Candidate> results) {}

    public List<Candidate> search(String title) throws
            IOException, InterruptedException {

        String url = BASE + "/search/movie?query="
                + URLEncoder.encode(title, StandardCharsets.UTF_8);

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Bearer " + token)
                .header("accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        HttpResponse<String> response =
                http.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("TMDB search failed for \"" + title
                    + "\" — HTTP " + response.statusCode());
        }

        return parse(response.body());
    }

    public List<Candidate> parse(String json) throws IOException {
        SearchResponse wrapped = mapper.readValue(json, SearchResponse.class);
        return wrapped.results() == null
                ? List.of()
                : List.copyOf(wrapped.results());
    }
}
