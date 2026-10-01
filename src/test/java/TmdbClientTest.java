import com.efang.Candidate;
import com.efang.TmdbClient;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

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
}
