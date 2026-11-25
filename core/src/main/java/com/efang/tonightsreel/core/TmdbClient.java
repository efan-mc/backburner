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
import java.util.Comparator;
import java.util.List;
/*
    Client for the TMDB API
    Responses are cached to disk, null cacheDir means no cache (server uses database)
 */
public class TmdbClient {
    private final HttpClient http;
    private final ObjectMapper mapper;
    private final String token;
    private final Path cacheDir; // cache location
    private final String base;

    private static final String DEFAULT_BASE =
            "https://api.themoviedb.org/3";

    // Actors shown on the page
    static final int TOP_CAST = 3;

    // Used when TMDB sends 429 without a usable Retry-After
    static final Duration DEFAULT_RETRY_AFTER = Duration.ofSeconds(10);

    public TmdbClient(String token, Path cacheDir) {
        this(token, cacheDir, DEFAULT_BASE);
    }

    public TmdbClient(String token, Path cacheDir, String base) {
        this.token = token;
        this.cacheDir = cacheDir;
        this.base = base; // swapped for local fake in tests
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
            @JsonProperty("title") String title,
            @JsonProperty("runtime") Integer runtime,
            @JsonProperty("poster_path") String posterPath,
            @JsonProperty("backdrop_path") String backdropPath,
            @JsonProperty("overview") String overview,
            @JsonProperty("tagline") String tagline,
            @JsonProperty("release_date") String releaseDate,
            @JsonProperty("vote_average") double voteAverage,
            @JsonProperty("genres") List<Named> genres,
            @JsonProperty("keywords") KeywordsBlock keywords,
            @JsonProperty("credits") CreditsBlock credits
    ) {}

    record Named(@JsonProperty("name") String name) {}
    record KeywordsBlock(@JsonProperty("keywords") List<Named> keywords) {}
    record CreditsBlock(@JsonProperty("crew") List<CrewMember> crew,
                        @JsonProperty("cast") List<CastMember> cast) {}
    record CrewMember(@JsonProperty("name") String name,
                      @JsonProperty("job") String job) {}
    record CastMember(@JsonProperty("name") String name,
                      @JsonProperty("order") int order) {}

    // Searches by title, returns all relevant information
    public List<Candidate> search(String title) throws
            IOException, InterruptedException {
        String url = base + "/search/movie?query="
                + URLEncoder.encode(title, StandardCharsets.UTF_8);

        return parse(fetch(url));
    }
    // Checks for cache before sending request
    private String fetch(String url) throws IOException, InterruptedException {
        if (cacheDir != null && Files.exists(cachePath(url))) {
            return Files.readString(cachePath(url));
        }

        HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                .header("Authorization", "Bearer " + token)
                .header("accept", "application/json")
                .timeout(Duration.ofSeconds(15))
                .GET()
                .build();

        HttpResponse<String> response =
                http.send(request, HttpResponse.BodyHandlers.ofString());

        if (response.statusCode() == 429) {
            throw new TmdbRateLimitedException(retryAfter(response));
        }
        if (response.statusCode() != 200) {
            throw new IOException("TMDB GET failed: "
                    + response.statusCode() + " " + url);
        }
        if (cacheDir == null) {
            return response.body();
        }

        // adds to cache if it hasn't been fetched before
        Path cached = cachePath(url);
        Files.createDirectories(cacheDir);
        Path tmp = Files.createTempFile(cacheDir, "tmdb-", ".tmp");
        Files.writeString(tmp, response.body());
        Files.move(tmp, cached, StandardCopyOption.ATOMIC_MOVE,
                StandardCopyOption.REPLACE_EXISTING);

        return response.body();
    }

    // Retry-After in seconds, anything else falls back to the default
    private static Duration retryAfter(HttpResponse<?> response) {
        try {
            return response.headers().firstValue("Retry-After")
                    .map(v -> Duration.ofSeconds(Long.parseLong(v.trim())))
                    .orElse(DEFAULT_RETRY_AFTER);
        } catch (NumberFormatException e) {
            return DEFAULT_RETRY_AFTER;
        }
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
        return parseFilm(json).details();
    }

    // Same body, plus the fields the catalog stores
    public TmdbFilm parseFilm(String json) throws IOException {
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

        FilmDetails details = new FilmDetails(r.id(), r.releaseDate(), r.voteAverage(),
                names(r.genres()), keywords, directors);
        // Billing order, TMDB usually sends it sorted but doesn't promise to
        List<String> topCast = r.credits() == null || r.credits().cast() == null
                ? List.of()
                : r.credits().cast().stream()
                .sorted(Comparator.comparingInt(CastMember::order))
                .map(CastMember::name)
                .limit(TOP_CAST)
                .toList();

        return new TmdbFilm(details, r.title(), r.runtime(), r.posterPath(),
                blankToNull(r.backdropPath()), blankToNull(r.overview()), blankToNull(r.tagline()), topCast);
    }

    // TMDB sends "" for a missing tagline or overview
    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s;
    }

    // Null-safe
    private static List<String> names(List<Named> items) {
        return items == null
                ? List.of()
                : items.stream().map(Named::name).toList();
    }

    // Fetches genres, keywords and credits for single film
    public FilmDetails details(int tmdbId) throws IOException, InterruptedException {
        return film(tmdbId).details();
    }

    public TmdbFilm film(int tmdbId) throws IOException, InterruptedException {
        String url = base + "/movie/" + tmdbId
                + "?append_to_response=keywords,credits";

        return parseFilm(fetch(url));
    }
}
