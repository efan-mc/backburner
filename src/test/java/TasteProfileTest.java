import com.efang.FilmDetails;
import com.efang.Namespace;
import com.efang.Rated;
import com.efang.TasteProfile;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class TasteProfileTest {

    private static final double EPS = 1e-9;

    private static Rated rated(double stars, String date, List<String> genres,
                               List<String> keywords, String director) {
        return new Rated(new FilmDetails(0, date, 7.0, genres, keywords, List.of(director)), stars);
    }

    // mu = 4.0 across the three films
    private static final List<Rated> TRAINING = List.of(
            rated(5.0, "2000-01-01", List.of("Crime"), List.of("heist"), "X"),
            rated(4.0, "2005-01-01", List.of("Crime"), List.of("heist", "london"), "Y"),
            rated(3.0, "1975-01-01", List.of("Drama"), List.of("london"), "Y"));

    @Test
    void muIsTheMeanOfTrainingRatings() {
        assertEquals(4.0, TasteProfile.build(TRAINING, 4).mu(), EPS);
    }

    // Crime: n=2, m=4.5 -> (2/6) * 0.5
    @Test
    void affinityIsShrunkPerTag() {
        TasteProfile p = TasteProfile.build(TRAINING, 4);

        assertEquals(1.0 / 6, p.affinity(Namespace.GENRE, "Crime"), EPS);
        assertEquals(-0.2, p.affinity(Namespace.GENRE, "Drama"), EPS);
        assertEquals(-1.0 / 6, p.affinity(Namespace.KEYWORD, "london"), EPS);
        assertEquals(1.0 / 6, p.affinity(Namespace.DECADE, "2000s"), EPS);
        assertEquals(-1.0 / 6, p.affinity(Namespace.DIRECTOR, "Y"), EPS);
    }

    // Same name in two namespaces must not collide
    @Test
    void namespacesAreSeparate() {
        TasteProfile p = TasteProfile.build(TRAINING, 4);

        assertEquals(0.0, p.affinity(Namespace.KEYWORD, "Crime"), EPS);
    }

    @Test
    void unseenTagIsZero() {
        assertEquals(0.0, TasteProfile.build(TRAINING, 4).affinity(Namespace.KEYWORD, "hitman"), EPS);
    }

    // A tag listed twice on one film is one piece of evidence, not two
    @Test
    void duplicateTagOnOneFilmCountsOnce() {
        List<Rated> dupes = List.of(
                rated(5.0, "2000-01-01", List.of("Crime"), List.of("heist", "heist"), "X"),
                rated(3.0, "2000-01-01", List.of("Drama"), List.of("london"), "Y"));

        // mu = 4.0, heist: n=1, m=5.0 -> (1/5) * 1.0
        assertEquals(0.2, TasteProfile.build(dupes, 4).affinity(Namespace.KEYWORD, "heist"), EPS);
    }

    private static Rated voted(double stars, double tmdb, List<String> keywords) {
        return new Rated(new FilmDetails(0, "2000-01-01", tmdb,
                List.of(), keywords, List.of()), stars);
    }

    private static FilmDetails withVote(double tmdb) {
        return new FilmDetails(0, "2000-01-01", tmdb, List.of(), List.of(), List.of());
    }

    // Least squares through (6,3) (8,4) (10,5): rating = 0 + 0.5 * tmdb
    @Test
    void baselineMapsCrowdRatingOntoYourScale() {
        TasteProfile p = TasteProfile.build(List.of(
                voted(3.0, 6.0, List.of()), voted(4.0, 8.0, List.of()), voted(5.0, 10.0, List.of())), 4);

        assertEquals(3.5, p.baseline(withVote(7.0)), EPS);
    }

    /*
        Fit: x=[6,6,8,8], y=[3,4,4,5] -> rating = 0.5 + 0.5 * tmdb
        Residuals: -0.5, +0.5, -0.5, +0.5
        "x" is on both -0.5 films: n=2 -> (2/6) * -0.5
     */
    @Test
    void affinityIsShrunkResidualAgainstTheCrowd() {
        TasteProfile p = TasteProfile.build(List.of(
                voted(3.0, 6.0, List.of("x")), voted(4.0, 6.0, List.of()),
                voted(4.0, 8.0, List.of("x")), voted(5.0, 8.0, List.of())), 4);

        assertEquals(-1.0 / 6, p.affinity(Namespace.KEYWORD, "x"), EPS);
    }

    // A film nobody on TMDB has rated can't use the crowd line
    @Test
    void filmWithNoVotesFallsBackToMu() {
        TasteProfile p = TasteProfile.build(List.of(
                voted(3.0, 6.0, List.of()), voted(4.0, 8.0, List.of()), voted(5.0, 10.0, List.of())), 4);

        assertEquals(4.0, p.baseline(withVote(0.0)), EPS);
    }

    // Every film rated the same by TMDB: no slope to fit, so baseline is mu
    @Test
    void flatCrowdRatingsGiveMuBaseline() {
        assertEquals(4.0, TasteProfile.build(TRAINING, 4).baseline(withVote(9.0)), EPS);
    }
}
