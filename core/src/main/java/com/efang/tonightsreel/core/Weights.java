package com.efang.tonightsreel.core;

import java.util.ArrayList;
import java.util.List;

public record Weights(double genre, double keyword, double decade, double director, double scale) {

    public static final Weights SHIPPED = new Weights(0.3, 0.4, 0.0, 0.3, 4.0);

    public Weights(double genre, double keyword, double decade, double director) {
        this(genre, keyword, decade, director, 1.0);
    }

    public double of(Namespace ns) {
        return switch (ns) {
            case GENRE -> genre;
            case KEYWORD -> keyword;
            case DECADE -> decade;
            case DIRECTOR -> director;
        };
    }

    // Every combination of four weights summing to 1, at 1/steps resolution
    // Counted in ints so 0.1 + 0.2 float error can't drop a combination
    public static List<Weights> simplex(int steps) {
        List<Weights> grid = new ArrayList<>();
        for (int g = 0; g <= steps; g++) {
            for (int k = 0; k <= steps - g; k++) {
                for (int d = 0; d <= steps - g - k; d++) {
                    int dir = steps - g - k - d;
                    grid.add(new Weights((double) g / steps, (double) k / steps,
                            (double) d / steps, (double) dir / steps));
                }
            }
        }
        return grid;
    }

    // The simplex repeated at each taste scale
    public static List<Weights> grid(int steps, double... scales) {
        List<Weights> grid = new ArrayList<>();
        for (double s : scales) {
            for (Weights w : simplex(steps)) {
                grid.add(new Weights(w.genre, w.keyword, w.decade, w.director, s));
            }
        }
        return grid;
    }

    @Override
    public String toString() {
        return "g=%.1f kw=%.1f dec=%.1f dir=%.1f scale=%.1f"
                .formatted(genre, keyword, decade, director, scale);
    }
}
