package com.efang.tonightsreel.service;

import com.efang.tonightsreel.core.LetterboxdFilm;
import com.efang.tonightsreel.core.MatchResult;
import com.efang.tonightsreel.core.MatchRule;
import com.efang.tonightsreel.core.TitleMatcher;
import com.efang.tonightsreel.core.TmdbClient;
import com.efang.tonightsreel.core.TmdbFilm;
import com.efang.tonightsreel.core.TmdbRateLimitedException;
import com.efang.tonightsreel.repository.FetchQueueRepository;
import com.efang.tonightsreel.repository.FetchQueueRepository.QueuedFilm;
import com.efang.tonightsreel.repository.FilmRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;


/*
    Drains film_fetch_queue. Each batch gets one virtual thread
    per film, the semaphore caps how many can talk to TMDB at once.
 */
@Service
public class FetchWorker {

    static final int MAX_ATTEMPTS = 5;
    static final Duration LEASE = Duration.ofMinutes(5);
    static final Duration BASE_BACKOFF = Duration.ofSeconds(30);

    private final FetchQueueRepository queue;
    private final FilmRepository films;
    private final TmdbClient tmdb;
    private final TransactionTemplate tx;
    private final Semaphore permits;
    private final int batchSize;
    private final int refreshBatch;
    private final Duration ratingMaxAge;

    private record Fetched(MatchRule rule, Integer tmdbId, TmdbFilm film) {}

    public FetchWorker(FetchQueueRepository queue, FilmRepository films, TmdbClient tmdb, TransactionTemplate tx,
                       @Value("${fetch.max-concurrent}") int maxConcurrent,
                       @Value("${fetch.batch-size}") int batchSize,
                       @Value("${fetch.refresh-batch}") int refreshBatch,
                       @Value("${fetch.rating-max-age}") Duration ratingMaxAge) {
        this.queue = queue;
        this.films = films;
        this.tmdb = tmdb;
        this.tx = tx;
        this.permits = new Semaphore(maxConcurrent);
        this.batchSize = batchSize;
        this.refreshBatch = refreshBatch;
        this.ratingMaxAge = ratingMaxAge;
    }

    // Keeps going while batches come back full
    @Scheduled(fixedDelayString = "${fetch.poll-delay}")
    public void poll() {
        int claimed;
        do {
            claimed = runOnce();
        } while (claimed == batchSize);
    }

    public int runOnce() {
        List<QueuedFilm> batch = queue.claim(batchSize, LEASE);
        // close() waits for every task
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            batch.forEach(f -> threads.submit(() -> process(f)));
        }
        return batch.size();
    }

    @Scheduled(fixedDelayString = "${fetch.refresh-delay}")
    public void refreshRatings() {
        refreshOnce();
    }

    // Re-fetches the oldest stale ratings, shares the permits with the queue. Returns how many it tried
    public int refreshOnce() {
        List<Integer> stale = films.staleRatings(ratingMaxAge, refreshBatch);
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            stale.forEach(id -> threads.submit(() -> refresh(id)));
        }
        return stale.size();
    }

    void refresh(int tmdbId) {
        try {
            TmdbFilm film;
            permits.acquire();
            try {
                film = tmdb.film(tmdbId);
            } finally {
                permits.release();
            }
            films.saveRating(tmdbId, film.details().voteAverage());
        } catch (TmdbRateLimitedException e) {
            // Left stale, the next run tries again
        } catch (IOException | RuntimeException e) {
            films.touchRating(tmdbId);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    void process(QueuedFilm f) {
        try {
            Fetched fetched = fetch(f);
            tx.executeWithoutResult(status -> {
                save(f, fetched);
                queue.complete(f.title(), f.year());
            });
        } catch (TmdbRateLimitedException e) {
            queue.release(f.title(), f.year(), e.retryAfter());
        } catch (IOException | RuntimeException e) {
            failed(f, e);
        } catch (InterruptedException e) {
            // Shutting down, the lease brings the row back
            Thread.currentThread().interrupt();
        }
    }

    private Fetched fetch(QueuedFilm f) throws IOException, InterruptedException {
        permits.acquire();
        try {
            LetterboxdFilm entry = new LetterboxdFilm(f.title(), f.year(), null, null);
            MatchResult result = TitleMatcher.match(entry, tmdb.search(f.title()));
            if (result.pick() == null) {
                return new Fetched(result.rule(), null, null);
            }
            int id = result.pick().tmdbId();
            // Another title may have matched this film already
            TmdbFilm film = films.exists(id) ? null : tmdb.film(id);
            return new Fetched(result.rule(), id, film);
        } finally {
            permits.release();
        }
    }

    private void save(QueuedFilm f, Fetched fetched) {
        if (fetched.tmdbId() == null) {
            films.saveFailed(f.title(), f.year());
        } else if (fetched.film() == null) {
            films.saveLink(f.title(), f.year(), fetched.tmdbId(), fetched.rule());
        } else {
            films.saveMatch(f.title(), f.year(), fetched.film(), fetched.rule());
        }
    }

    // Backs off 30s, 1m, 2m, 4m then gives up and stores it as FAILED
    private void failed(QueuedFilm f, Exception e) {
        if (f.attempts() + 1 >= MAX_ATTEMPTS) {
            tx.executeWithoutResult(status -> {
                films.saveFailed(f.title(), f.year());
                queue.complete(f.title(), f.year());
            });
        } else {
            queue.retry(f.title(), f.year(), BASE_BACKOFF.multipliedBy(1L << f.attempts()), e.toString());
        }
    }
}
