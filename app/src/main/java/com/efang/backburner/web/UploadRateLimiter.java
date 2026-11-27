package com.efang.backburner.web;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.UnknownHostException;
import java.time.Clock;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.OptionalLong;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

/*
    One upload can cost ~1,000 TMDB calls, so each client gets a few per window,
 */
@Component
public class UploadRateLimiter {

    // Most addresses tracked at once
    static final int MAX_TRACKED = 10_000;
    // Key for the shared window, can't clash with an address
    static final String EVERYONE = "*";
    // What a new address is told when the table is full
    static final long FULL_RETRY_SECONDS = 60;

    private record Window(long startMillis, AtomicInteger count) {}

    private final ConcurrentHashMap<String, Window> windows = new ConcurrentHashMap<>();
    private final int limit;
    private final int globalLimit;
    private final long windowMillis;
    // Never limited, for the owner testing the live site. Set from the environment, so no address is committed
    private final Set<String> exempt;
    private final Clock clock;

    @Autowired
    public UploadRateLimiter(@Value("${uploads.per-ip.limit}") int limit,
                             @Value("${uploads.global.limit}") int globalLimit,
                             @Value("${uploads.per-ip.window}") Duration window,
                             @Value("${uploads.exempt}") List<String> exempt) {
        this(limit, globalLimit, window, exempt, Clock.systemUTC());
    }

    UploadRateLimiter(int limit, int globalLimit, Duration window, List<String> exempt, Clock clock) {
        this.limit = limit;
        this.globalLimit = globalLimit;
        this.windowMillis = window.toMillis();
        this.exempt = exempt.stream().map(String::strip).filter(a -> !a.isEmpty())
                .map(UploadRateLimiter::key).collect(Collectors.toUnmodifiableSet());
        this.clock = clock;
    }

    // Empty means go ahead, otherwise the seconds to wait
    public OptionalLong acquire(String address) {
        long now = clock.millis();
        String key = key(address);
        if (exempt.contains(key)) return OptionalLong.empty();

        if (!windows.containsKey(key) && windows.size() >= MAX_TRACKED) {
            windows.values().removeIf(w -> now - w.startMillis() >= windowMillis);
            if (windows.size() >= MAX_TRACKED) return OptionalLong.of(FULL_RETRY_SECONDS);
        }

        Window mine = window(key, now);
        if (mine.count().incrementAndGet() > limit) return OptionalLong.of(retryAfter(mine, now));
        Window everyone = window(EVERYONE, now);
        if (everyone.count().incrementAndGet() > globalLimit) return OptionalLong.of(retryAfter(everyone, now));
        return OptionalLong.empty();
    }

    int tracked() {
        return windows.size();
    }

    /*
        IPv6 by its /64: one home or server gets a whole /64, so per-address keys would let
        one client rotate through endless addresses
     */
    static String key(String address) {
        if (address == null || !address.contains(":")) return address;
        try {
            byte[] bytes = InetAddress.getByName(address).getAddress();
            if (bytes.length != 16) return address;
            return HexFormat.of().formatHex(bytes, 0, 8) + "::/64";
        } catch (UnknownHostException e) {
            return address;
        }
    }

    private Window window(String key, long now) {
        return windows.compute(key, (k, w) ->
                w == null || now - w.startMillis() >= windowMillis ? new Window(now, new AtomicInteger()) : w);
    }

    // Seconds until the window resets, rounded up
    private long retryAfter(Window w, long now) {
        return Math.max(1, (w.startMillis() + windowMillis - now + 999) / 1000);
    }
}
