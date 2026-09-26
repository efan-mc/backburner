import com.efang.Candidate;
import com.efang.TmdbClient;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TmdbClientTest {

    // Loaded from the classpath, not a relative path — survives being
    // run from the IDE with a different working directory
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
}
