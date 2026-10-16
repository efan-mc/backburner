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
        var parsed = LetterboxdCsv.parse(Path.of(dir).resolve("watchlist.csv"));
        System.out.println(parsed.entries().size() + " entries, "
                + parsed.skippedCount() + " skipped");

        List<MatchResult> results = new ArrayList<>();
        Map<MatchResult, List<Candidate>> hitsFor = new HashMap<>();
        for (LetterboxdFilm e : parsed.entries()) {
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
