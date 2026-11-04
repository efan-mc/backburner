package com.efang;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class MatchHarness {
    public static void main(String[] args) throws Exception {
        Map<String, String> env = loadEnv(Path.of(".env"));
        String token = env.get("TMDB_TOKEN");
        String dir = env.get("TR_EXPORT_DIR");
        if (token == null || dir == null) {
            System.err.println("Set TMDB_TOKEN and TR_EXPORT_DIR");
            System.exit(1);
        }

        var client = new TmdbClient(token, Path.of(".cache/tmdb"));
        Path export = Path.of(dir);

        var watchlist = LetterboxdCsv.parse(export.resolve("watchlist.csv"));
        report("watchlist.csv", client, watchlist.entries(), watchlist.skippedCount());

        // Ratings match on the same film fields; the stars aren't needed yet
        var ratings = LetterboxdCsv.parseRatings(export.resolve("ratings.csv"));
        List<LetterboxdFilm> rated = ratings.entries().stream()
                .map(RatedFilm::film)
                .toList();
        List<MatchResult> ratedResults =
                report("ratings.csv", client, rated, ratings.skippedCount());
        enrich(client, ratedResults);
    }

    // Matches every film against TMDB and prints the summary, failures and tiebreaks
    private static List<MatchResult> report(String label, TmdbClient client,
                               List<LetterboxdFilm> films, int skipped) throws Exception {
        System.out.printf("%n=== %s: %d entries, %d skipped ===%n", label, films.size(), skipped);

        List<MatchResult> results = new ArrayList<>();
        Map<MatchResult, List<Candidate>> hitsFor = new HashMap<>();
        for (LetterboxdFilm e : films) {
            List<Candidate> hits = client.search(e.name());
            MatchResult r = TitleMatcher.match(e, hits);
            results.add(r);
            hitsFor.put(r, hits);
        }

        int total = results.size();
        Map<MatchRule, Long> byRule = results.stream()
                .collect(Collectors.groupingBy(MatchResult::rule, Collectors.counting()));
        long tiebroken = results.stream().filter(MatchResult::tiebroken).count();
        long matched = total - byRule.getOrDefault(MatchRule.FAILED, 0L);
        long confident = results.stream().filter(MatchResult::confident).count();

        System.out.println("\n Summary");
        for (MatchRule rule : MatchRule.values()) {
            System.out.printf("%-16s %d%n", rule, byRule.getOrDefault(rule, 0L));
        }
        System.out.printf("tiebroken        %d%n", tiebroken);
        System.out.printf("matched          %.1f%% (%d/%d)%n", 100.0 * matched / total, matched, total);
        System.out.printf("confident        %.1f%% (%d/%d)%n", 100.0 * confident / total, confident, total);

        System.out.println("\n Failed");
        for (MatchResult r : results) {
            if (r.rule() != MatchRule.FAILED) continue;
            System.out.printf("%s (%d)%n", r.entry().name(), r.entry().year());
            for (Candidate c : hitsFor.get(r).stream().limit(3).toList()) {
                System.out.printf("    -> %s (%s) votes=%d%n", c.title(),
                        yearOf(c), c.voteCount());
            }
        }

        System.out.println("\n Tiebroken");
        for (MatchResult r : results) {
            if (!r.tiebroken()) continue;
            System.out.printf("%s (%d) -> picked tmdb %d, votes=%d%n",
                    r.entry().name(), r.entry().year(),
                    r.pick().tmdbId(), r.pick().voteCount());
        }
        return results;
    }

    // Fetches details for every matched film and reports tag coverage
    private static void enrich(TmdbClient client, List<MatchResult> results) throws Exception {
        List<FilmDetails> enriched = new ArrayList<>();
        for (MatchResult r : results) {
            if (r.pick() == null) continue; // failed matches are dropped, but already counted
            enriched.add(client.details(r.pick().tmdbId()));
        }

        long noKeywords = enriched.stream().filter(d -> d.keywords().isEmpty()).count();
        long noDirector = enriched.stream().filter(d -> d.directors().isEmpty()).count();
        long noYear = enriched.stream().filter(d -> d.releaseYear().isEmpty()).count();
        double avgKeywords = enriched.stream()
                .mapToInt(d -> d.keywords().size()).average().orElse(0);

        System.out.println("\n Enrichment");
        System.out.printf("enriched         %d%n", enriched.size());
        System.out.printf("no keywords      %d%n", noKeywords);
        System.out.printf("no director      %d%n", noDirector);
        System.out.printf("no year          %d%n", noYear);
        System.out.printf("avg keywords     %.1f%n", avgKeywords);
    }

    private static Map<String, String> loadEnv(Path file) throws IOException {
        Map<String, String> env = new HashMap<>();
        if (Files.exists(file)) {
            for (String line : Files.readAllLines(file)) {
                line = line.strip();
                if (line.isEmpty() || line.startsWith("#") || !line.contains("=")) continue;
                int eq = line.indexOf('=');
                env.put(line.substring(0, eq).strip(), line.substring(eq + 1).strip());
            }
        }
        env.putAll(System.getenv());
        return env;
    }

    private static String yearOf(Candidate c) {
        var y = c.releaseYear();
        return y.isPresent() ? String.valueOf(y.getAsInt()) : "?";
    }
}
