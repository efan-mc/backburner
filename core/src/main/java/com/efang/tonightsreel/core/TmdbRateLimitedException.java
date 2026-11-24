package com.efang.tonightsreel.core;

import java.io.IOException;
import java.time.Duration;

public class TmdbRateLimitedException extends IOException {

    private final Duration retryAfter;

    public TmdbRateLimitedException(Duration retryAfter) {
        super("TMDB rate limit exceeded, retry after " + retryAfter.toSeconds() + "s");
        this.retryAfter = retryAfter;
    }

    public Duration retryAfter() {
        return retryAfter;
    }
}
