package com.efang.backburner.service;

import com.efang.backburner.core.LetterboxdFilm;
import com.efang.backburner.core.MatchResult;
import com.efang.backburner.core.MatchRule;
import com.efang.backburner.core.TitleMatcher;
import com.efang.backburner.core.TmdbClient;
import com.efang.backburner.core.TmdbFilm;
import com.efang.backburner.core.TmdbRateLimitedException;
import com.efang.backburner.repository.FetchQueueRepository;
import com.efang.backburner.repository.FetchQueueRepository.QueuedFilm;
import com.efang.backburner.repository.FilmRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Semaphore;
import java.util.concurrent.atomic.AtomicLong;


/*
    Drains film_fetch_queue. Each batch gets one virtual thread
    per film, the semaphore caps how many can talk to TMDB at once.
 */
@Service
public class FetchWorker {

    static final int MAX_ATTEMPTS = 5;
    static final Duration LEASE = Duration.ofMinutes(5);
    static final Duration BASE_BACKOFF = Duration.ofSeconds(30);
    // A 429 saying "Retry-After: 0" would otherwise have the same row reclaimed straight away, in a loop
    static final Duration MIN_RATE_LIMIT_WAIT = Duration.ofSeconds(5);

    private static final Logger log = LoggerFactory.getLogger(FetchWorker.class);

    private final FetchQueueRepository queue;
    private final FilmRepository films;
    private final TmdbClient tmdb;
    private final TransactionTemplate tx;
    private final Semaphore permits;
    private final int batchSize;
    private final int refreshBatch;
    private final Duration ratingMaxAge;
    private final Duration metadataMaxAge;

    /*
        When the queue next has due work. Between polls the worker only checks this, not the database,
        so an idle app isn't querying Postgres every 2 seconds.
        MIN means check now: at startup, and after anything is queued
     */
    private volatile Instant nextDue = Instant.MIN;
    // Counts wakes, so one that lands during a drain isn't lost
    private final AtomicLong wakes = new AtomicLong();

    private record Fetched(MatchRule rule, Integer tmdbId, TmdbFilm film) {}

    public FetchWorker(FetchQueueRepository queue, FilmRepository films, TmdbClient tmdb, TransactionTemplate tx,
                       @Value("${fetch.max-concurrent}") int maxConcurrent,
                       @Value("${fetch.batch-size}") int batchSize,
                       @Value("${fetch.refresh-batch}") int refreshBatch,
                       @Value("${fetch.rating-max-age}") Duration ratingMaxAge,
                       @Value("${fetch.metadata-max-age}") Duration metadataMaxAge) {
        this.queue = queue;
        this.films = films;
        this.tmdb = tmdb;
        this.tx = tx;
        this.permits = new Semaphore(maxConcurrent);
        this.batchSize = batchSize;
        this.refreshBatch = refreshBatch;
        this.ratingMaxAge = ratingMaxAge;
        this.metadataMaxAge = metadataMaxAge;
    }

    // Keeps going while batches come back full, then sleeps until the next row is due or something is queued
    @Scheduled(fixedDelayString = "${fetch.poll-delay}")
    public void poll() {
        if (Instant.now().isBefore(nextDue)) return;

        long seen = wakes.get();
        int claimed;
        do {
            claimed = runOnce();
        } while (claimed == batchSize);

        nextDue = queue.nextDue().orElse(Instant.MAX);
        // Something was queued while draining, the query above may have run before it committed
        if (wakes.get() != seen) nextDue = Instant.MIN;
    }

    // An upload committed new rows
    @EventListener(FilmsQueued.class)
    public void wake() {
        wakes.incrementAndGet();
        nextDue = Instant.MIN;
    }

    Instant nextDue() {
        return nextDue;
    }

    public int runOnce() {
        List<QueuedFilm> batch = queue.claim(batchSize, LEASE);
        // close() waits for every task
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            batch.forEach(f -> threads.submit(() -> process(f)));
        }
        return batch.size();
    }

    // Once a day, so the database isn't woken hourly for it. Also retries titles an outage made us give up on
    @Scheduled(cron = "${fetch.refresh-cron}")
    public void refreshRatings() {
        refreshOnce();
        if (queue.requeueErrored() > 0) wake();
    }

    /*
        Re-fetches the oldest stale films, sharing the permits with the queue. Returns how many it tried.
        Metadata older than metadataMaxAge is replaced in full first (TMDB allows caching for 6 months),
        then ratings older than ratingMaxAge are refreshed on their own
     */
    public int refreshOnce() {
        int tried = refreshAll(films.staleMetadata(metadataMaxAge, refreshBatch), true);
        return tried + refreshAll(films.staleRatings(ratingMaxAge, refreshBatch), false);
    }

    private int refreshAll(List<Integer> ids, boolean full) {
        try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
            ids.forEach(id -> threads.submit(() -> refresh(id, full)));
        }
        return ids.size();
    }

    void refresh(int tmdbId, boolean full) {
        try {
            TmdbFilm film;
            permits.acquire();
            try {
                film = tmdb.film(tmdbId);
            } finally {
                permits.release();
            }
            if (full) films.saveDetails(film);
            else films.saveRating(tmdbId, film.details().voteAverage());
        } catch (TmdbRateLimitedException e) {
            // Left stale, the next run tries again
        } catch (IOException | RuntimeException e) {
            if (full) films.touchMetadata(tmdbId);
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
            Duration wait = e.retryAfter().compareTo(MIN_RATE_LIMIT_WAIT) < 0 ? MIN_RATE_LIMIT_WAIT : e.retryAfter();
            queue.release(f.title(), f.year(), wait);
        } catch (IOException | RuntimeException e) {
            recordFailure(f, e);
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

    // Backs off 30s, 1m, 2m, 4m then gives up and stores it as FAILED, marked errored so the daily run retries it
    // If even recording the failure fails (database blip), log it; the lease brings the row back in 5 minutes
    private void recordFailure(QueuedFilm f, Exception e) {
        try {
            failed(f, e);
        } catch (RuntimeException secondary) {
            log.warn("Couldn't record failure for {} ({}): {}", f.title(), f.year(), secondary.toString());
        }
    }

    private void failed(QueuedFilm f, Exception e) {
        if (f.attempts() + 1 >= MAX_ATTEMPTS) {
            tx.executeWithoutResult(status -> {
                films.saveErrored(f.title(), f.year());
                queue.complete(f.title(), f.year());
            });
        } else {
            queue.retry(f.title(), f.year(), BASE_BACKOFF.multipliedBy(1L << f.attempts()), e.toString());
        }
    }
}
