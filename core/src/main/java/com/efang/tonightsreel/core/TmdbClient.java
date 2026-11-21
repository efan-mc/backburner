package com.efang.tonightsreel.core;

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
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.List;
/*
    Client for the TMDB API
    Responses are cached to disk
 */
public class TmdbClient {
    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String token;
    private final Path cacheDir; // cache location

    private static final String BASE =
            "https://api.themoviedb.org/3";

    public TmdbClient(String token, Path cacheDir) {
        this.token = token;
        this.cacheDir = cacheDir;
        this.http = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(10))
                .build();
        // Only takes what is needed from call
        this.mapper = new ObjectMapper()
                .disable(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES);
    }

    // Only results are relevant
    record SearchResponse(@JsonProperty("results") List<Candidate> results) {}

    // records for details response from TMDB json file
    record DetailsResponse(
            @JsonProperty("id") int id,
            @JsonProperty("release_date") String releaseDate,
            @JsonProperty("vote_average") double voteAverage,
            @JsonProperty("genres") List<Named> genres,
            @JsonProperty("keywords") KeywordsBlock keywords,
            @JsonProperty("credits") CreditsBlock credits
    ) {}

    record Named(@JsonProperty("name") String name) {}
    record KeywordsBlock(@JsonProperty("keywords") List<Named> keywords) {}
    record CreditsBlock(@JsonProperty("crew") List<CrewMember> crew) {}
    record CrewMember(@JsonProperty("name") String name,
                      @JsonProperty("job") String job) {}

    // Searches by title, returns all relevant information
    public List<Candidate> search(String title) throws
            IOException, InterruptedException {
        String url = BASE + "/search/movie?query="
                + URLEncoder.encode(title, StandardCharsets.UTF_8);

        return parse(fetch(url));
    }
    // Checks for cache before sending request
    private String fetch(String url) throws IOException, InterruptedException {
        Path cached = cachePath(url);
        if (Files.exists(cached)) {
            return Files.readString(cached);
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Bearer " + token)
                .header("accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        HttpResponse<String> response =
                http.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() != 200) {
            throw new IOException("TMDB GET failed: "
                    + response.statusCode() + url);
        }

        // adds to cache if it hasn't been fetched before
        Files.createDirectories(cacheDir);
        Path tmp = Files.createTempFile(cacheDir, "tmdb-", ".tmp");
        Files.writeString(tmp, response.body());
        Files.move(tmp, cached, StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);

        return response.body();
    }

    // Deserialises a TMDB search response body into Candidates
    public List<Candidate> parse(String json) throws IOException {
        SearchResponse wrapped = mapper.readValue(json, SearchResponse.class);
        return wrapped.results() == null
                ? List.of()
                : List.copyOf(wrapped.results());
    }

    // Maps a request URL to the file its response its cached in
    public Path cachePath(String url) {
        try {
            // Hashed to remove unsafe titles for filenames
            byte[] hash = MessageDigest.getInstance("SHA-256")
                    .digest(url.getBytes(StandardCharsets.UTF_8));
            StringBuilder hex = new  StringBuilder();
            for (byte b : hash) {
                hex.append("%02x".formatted(b));
            }
            return cacheDir.resolve(hex + ".json");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    // Deserialises a TMDB details body and flattens it into tag lists
    public FilmDetails parseDetails(String json) throws IOException {
        DetailsResponse r = mapper.readValue(json, DetailsResponse.class);

        List<String> keywords = r.keywords() == null
                ? List.of()
                : names(r.keywords().keywords());

        List<String> directors = r.credits() == null || r.credits().crew() == null
                ? List.of()
                : r.credits().crew().stream()
                .filter(c -> "Director".equals(c.job()))
                .map(CrewMember::name)
                .distinct()
                .toList();

        return new FilmDetails(r.id(), r.releaseDate(), r.voteAverage(),
                names(r.genres()), keywords, directors);
    }

    // Null-safe
    private static List<String> names(List<Named> items) {
        return items == null
                ? List.of()
                : items.stream().map(Named::name).toList();
    }

    // Fetches genres, keywords and credits for single film
    public FilmDetails details(int tmdbId) throws IOException, InterruptedException {
        String url = BASE + "/movie/" + tmdbId
                + "?append_to_response=keywords,credits";

        return parseDetails(fetch(url));
    }
}
