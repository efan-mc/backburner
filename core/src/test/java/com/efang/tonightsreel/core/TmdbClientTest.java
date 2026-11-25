package com.efang.tonightsreel.core;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

public class TmdbClientTest {

    private static final String BASE_SEARCH =
            "https://api.themoviedb.org/3/search/movie";

    // Loaded from the classpath
    private static String fixture(String name) throws Exception {
        try (var in = TmdbClientTest.class
                .getResourceAsStream("/tmdb/" + name)) {
            assertNotNull(in, "missing fixture: /tmdb/" + name);
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    // 1st Iteration
    @Test
    void parsesSearchResultsIgnoringUnmappedFields() throws Exception {
        var client = new TmdbClient("unused", Path.of(".cache/tmdb"));

        List<Candidate> hits = client.parse(fixture("search-snatch.json"));

        assertFalse(hits.isEmpty());
        Candidate snatch = hits.get(0);
        assertEquals(107, snatch.tmdbId());
        assertEquals("Snatch", snatch.title());
        assertEquals(2000, snatch.releaseYear().orElseThrow());
    }

    @Test
    void emptyResultsGiveAnEmptyList() throws Exception {
        var client = new TmdbClient("unused", Path.of(".cache/tmdb"));
        assertTrue(client.parse("{\"page\":1,\"results\":[]}").isEmpty());
    }

    @Test
    void cacheIsScopedToCacheDir(@TempDir Path cache) {
        var client = new TmdbClient("unused", cache);
        String url = BASE_SEARCH + "?query=Snatch";

        Path first = client.cachePath(url);

        assertEquals(first, client.cachePath(url));
        assertTrue(first.startsWith(cache));
        assertTrue(first.getFileName().toString().endsWith(".json"));
        assertNotEquals(first, client.cachePath(url + "&page=2"));
    }

    @Test
    void cacheResponseIsReadWithNoCall(@TempDir Path cache) throws Exception {
        var client = new TmdbClient("fake-token", cache);

        Path seeded = client.cachePath(BASE_SEARCH + "?query=Snatch");
        Files.createDirectories(cache);
        Files.writeString(seeded, fixture("search-snatch.json"));

        List<Candidate> hits = client.search("Snatch");

        assertEquals(107, hits.get(0).tmdbId());
    }

    @Test
    void parseDetailsIntoTags() throws Exception {
        var client = new TmdbClient("unused", Path.of(".cache/tmdb"));

        FilmDetails snatch = client.parseDetails(fixture("details-snatch.json"));

        assertEquals(107, snatch.tmdbId());
        assertEquals(List.of("Crime", "Comedy"), snatch.genres());
        assertEquals(23, snatch.keywords().size());
        assertTrue(snatch.keywords().contains("diamond heist"));
        // Exact match, crew also has "Second Unit Director", "Action Director" etc.
        assertEquals(List.of("Guy Ritchie"), snatch.directors());
        assertEquals(2000, snatch.releaseYear().orElseThrow());
        assertEquals(7.831, snatch.voteAverage(), 1e-9);
    }

    @Test
    void detailsReadFromCache(@TempDir Path cache) throws Exception {
        var client = new TmdbClient("fake-token", cache);

        Path seeded = client.cachePath(
                "https://api.themoviedb.org/3/movie/107?append_to_response=keywords,credits");
        Files.createDirectories(cache);
        Files.writeString(seeded, fixture("details-snatch.json"));

        FilmDetails snatch = client.details(107);

        assertEquals(List.of("Guy Ritchie"), snatch.directors());
    }

    @Test
    void parseFilmKeepsCatalogFields() throws Exception {
        var client = new TmdbClient("unused", Path.of(".cache/tmdb"));

        TmdbFilm snatch = client.parseFilm(fixture("details-snatch.json"));

        assertEquals("Snatch", snatch.title());
        assertEquals(103, snatch.runtimeMinutes());
        assertEquals("/kIBMvdZ3qLUycHLbT6IFs7UtaCq.jpg", snatch.posterPath());
        assertEquals(List.of("Guy Ritchie"), snatch.details().directors());
        assertEquals("/32V4uHVRU2fbDsQl1dsYsZm3uba.jpg", snatch.backdropPath());
        assertEquals("Stealin' stones and breakin' bones.", snatch.tagline());
        assertTrue(snatch.overview().startsWith("Unscrupulous boxing promoters"));
        assertEquals(List.of("Jason Statham", "Alan Ford", "Stephen Graham"), snatch.topCast());
    }

    // Cast comes back in billing order even if TMDB sends it shuffled, blanks become null
    @Test
    void castIsBillingOrderAndBlanksAreNull() throws Exception {
        var client = new TmdbClient("unused", null);
        String json = """
                {"id": 1, "title": "X", "vote_average": 6.0, "tagline": "", "overview": " ",
                 "credits": {"crew": [], "cast": [{"name": "C", "order": 2}, {"name": "A", "order": 0},
                                                  {"name": "D", "order": 3}, {"name": "B", "order": 1}]}}""";

        TmdbFilm film = client.parseFilm(json);

        assertEquals(List.of("A", "B", "C"), film.topCast());
        assertNull(film.tagline());
        assertNull(film.overview());
        assertNull(film.backdropPath());
    }

    // Server passes no cache dir, the database is its cache
    @Test
    void withoutCacheDirEveryCallGoesToTmdb() throws Exception {
        try (var tmdb = new FakeTmdb(200, null, fixture("search-snatch.json"))) {
            var client = new TmdbClient("real-token", null, tmdb.base());

            client.search("Snatch");
            assertEquals(107, client.search("Snatch").get(0).tmdbId());

            assertEquals(2, tmdb.calls.get());
            assertEquals("Bearer real-token", tmdb.authorization);
        }
    }

    @Test
    void rateLimitCarriesRetryAfter() throws Exception {
        try (var tmdb = new FakeTmdb(429, "7", "")) {
            var client = new TmdbClient("t", null, tmdb.base());

            var e = assertThrows(TmdbRateLimitedException.class, () -> client.film(107));

            assertEquals(Duration.ofSeconds(7), e.retryAfter());
        }
    }

    @Test
    void rateLimitWithoutUsableRetryAfterUsesDefault() throws Exception {
        try (var missing = new FakeTmdb(429, null, "");
             var garbage = new FakeTmdb(429, "soon", "")) {
            var e1 = assertThrows(TmdbRateLimitedException.class,
                    () -> new TmdbClient("t", null, missing.base()).film(107));
            var e2 = assertThrows(TmdbRateLimitedException.class,
                    () -> new TmdbClient("t", null, garbage.base()).film(107));

            assertEquals(TmdbClient.DEFAULT_RETRY_AFTER, e1.retryAfter());
            assertEquals(TmdbClient.DEFAULT_RETRY_AFTER, e2.retryAfter());
        }
    }

    // Worker retries both but only waits for TMDB on a 429
    @Test
    void otherErrorsArePlainIoExceptions() throws Exception {
        try (var tmdb = new FakeTmdb(500, null, "")) {
            var client = new TmdbClient("t", null, tmdb.base());

            IOException e = assertThrows(IOException.class, () -> client.film(107));

            assertFalse(e instanceof TmdbRateLimitedException);
            assertTrue(e.getMessage().contains("500"), e.getMessage());
        }
    }

    // Local stand-in for TMDB, same response every time and counts calls
    private static final class FakeTmdb implements AutoCloseable {
        final HttpServer server;
        final AtomicInteger calls = new AtomicInteger();
        volatile String authorization;

        FakeTmdb(int status, String retryAfter, String body) throws IOException {
            server = HttpServer.create(new InetSocketAddress("localhost", 0), 0);
            server.createContext("/", exchange -> {
                calls.incrementAndGet();
                authorization = exchange.getRequestHeaders().getFirst("Authorization");
                if (retryAfter != null) exchange.getResponseHeaders().add("Retry-After", retryAfter);
                byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
                exchange.getResponseBody().write(bytes);
                exchange.close();
            });
            server.start();
        }

        String base() {
            return "http://localhost:" + server.getAddress().getPort();
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
