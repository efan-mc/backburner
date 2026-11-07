import com.efang.Evaluation;
import com.efang.FilmDetails;
import com.efang.Rated;
import com.efang.Weights;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class EvaluationTest {

    private static List<Rated> films(int count) {
        List<Rated> out = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            // Genre carries all the signal; keywords are unique per film, so pure noise
            String genre = i % 2 == 0 ? "Loved" : "Hated";
            double stars = i % 2 == 0 ? 5.0 : 1.0;
            out.add(new Rated(new FilmDetails(i, "2000-01-01", 7.0,
                    List.of(genre), List.of("kw" + i), List.of("Same Director")), stars));
        }
        return out;
    }

    @Test
    void foldsPartitionTheData() {
        List<Rated> all = films(23);
        List<List<Rated>> folds = Evaluation.folds(all, 5, 42);

        assertEquals(5, folds.size());
        Set<Rated> seen = new HashSet<>();
        for (List<Rated> f : folds) {
            assertTrue(f.size() == 4 || f.size() == 5, "balanced sizes");
            for (Rated r : f) assertTrue(seen.add(r), "no film in two folds");
        }
        assertEquals(new HashSet<>(all), seen);
    }

    @Test
    void foldsAreReproducibleForASeed() {
        List<Rated> all = films(23);

        assertEquals(Evaluation.folds(all, 5, 42), Evaluation.folds(all, 5, 42));
        assertNotEquals(Evaluation.folds(all, 5, 42), Evaluation.folds(all, 5, 7));
    }

    // Planted signal: the search must put weight on genre and rank perfectly
    @Test
    void gridSearchFindsThePlantedSignal() {
        Evaluation.Fit fit = Evaluation.bestWeights(films(100), Weights.simplex(10), 5, 42, 4);

        assertTrue(fit.weights().genre() > 0, "genre weight should be non-zero: " + fit.weights());
        assertEquals(1.0, fit.spearman(), 1e-9);
    }

    // Ratings exactly track TMDB: scale 0 (crowd alone) must already rank perfectly
    @Test
    void crowdBaselineIsUsedInHeldOutPredictions() {
        List<Rated> crowd = new ArrayList<>();
        for (int i = 0; i < 50; i++) {
            double tmdb = 2.0 + (i % 9);
            crowd.add(new Rated(new FilmDetails(i, "2000-01-01", tmdb,
                    List.of("Drama"), List.of("kw" + i), List.of("D" + i)), tmdb / 2));
        }

        Evaluation.Fit fit = Evaluation.bestWeights(crowd, Weights.grid(10, 0.0), 5, 42, 4);

        assertEquals(1.0, fit.spearman(), 1e-9);
    }

    // Held-out films never see their own rating: unique keywords give zero signal
    @Test
    void keywordsOnlyScoreZeroWhenTheyNeverRepeat() {
        Evaluation.Fit fit = Evaluation.bestWeights(films(100),
                List.of(new Weights(0, 1, 0, 0)), 5, 42, 4);

        assertEquals(0.0, fit.spearman(), 1e-9);
    }
}
