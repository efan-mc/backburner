package com.efang.backburner.web;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

// Plain unit test with a clock that only moves when told to
class UploadRateLimiterTest {

    private static final class MovableClock extends Clock {
        Instant now = Instant.parse("2026-11-25T00:00:00Z");

        @Override public ZoneOffset getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return this; }
        @Override public Instant instant() { return now; }
    }

    private final MovableClock clock = new MovableClock();
    private final UploadRateLimiter limiter = new UploadRateLimiter(2, 5, Duration.ofHours(1), List.of(), clock);

    // The owner's address skips both limits and doesn't eat into everyone else's allowance
    @Test
    void exemptAddressIsNeverLimited() {
        UploadRateLimiter owner = new UploadRateLimiter(2, 5, Duration.ofHours(1), List.of("9.9.9.9"), clock);

        for (int i = 0; i < 20; i++) assertTrue(owner.acquire("9.9.9.9").isEmpty());
        for (int i = 1; i <= 5; i++) assertTrue(owner.acquire("10.0.0." + i).isEmpty());
        assertFalse(owner.acquire("1.1.1.1").isEmpty());
    }

    @Test
    void limitPerAddressThenWaitTillTheWindowEnds() {
        assertTrue(limiter.acquire("1.1.1.1").isEmpty());
        assertTrue(limiter.acquire("1.1.1.1").isEmpty());

        assertEquals(OptionalLong.of(3600), limiter.acquire("1.1.1.1"));
    }

    @Test
    void eachAddressHasItsOwnAllowance() {
        limiter.acquire("1.1.1.1");
        limiter.acquire("1.1.1.1");

        assertTrue(limiter.acquire("2.2.2.2").isEmpty());
    }

    @Test
    void windowResetsAfterAnHour() {
        limiter.acquire("1.1.1.1");
        limiter.acquire("1.1.1.1");
        clock.now = clock.now.plus(Duration.ofMinutes(45));
        assertEquals(OptionalLong.of(900), limiter.acquire("1.1.1.1"));

        clock.now = clock.now.plus(Duration.ofMinutes(15));

        assertTrue(limiter.acquire("1.1.1.1").isEmpty());
    }

    // Five different addresses use up the global allowance, the sixth is turned away
    @Test
    void globalCapAcrossAllAddresses() {
        for (int i = 1; i <= 5; i++) assertTrue(limiter.acquire("10.0.0." + i).isEmpty());

        assertTrue(limiter.acquire("10.0.0.6").isPresent());
    }

    // Rotating through addresses in one /64 is still one client
    @Test
    void ipv6IsLimitedPerSlash64() {
        assertTrue(limiter.acquire("2001:db8:1:2::1").isEmpty());
        assertTrue(limiter.acquire("2001:db8:1:2:ffff::9").isEmpty());

        assertTrue(limiter.acquire("2001:db8:1:2:abcd::7").isPresent());
        assertTrue(limiter.acquire("2001:db8:1:3::1").isEmpty());
    }

    @Test
    void keysAreStable() {
        assertEquals("1.1.1.1", UploadRateLimiter.key("1.1.1.1"));
        assertEquals(UploadRateLimiter.key("2001:db8::1"), UploadRateLimiter.key("2001:0db8:0000:0000:ffff::2"));
        assertEquals("not-an-ip:", UploadRateLimiter.key("not-an-ip:"));
    }

    // A flood of new addresses can't grow the table past its cap; live windows aren't evicted
    @Test
    void trackedAddressesAreCapped() {
        UploadRateLimiter big = new UploadRateLimiter(1, Integer.MAX_VALUE, Duration.ofHours(1), List.of(), clock);
        for (int i = 0; i < UploadRateLimiter.MAX_TRACKED + 500; i++) big.acquire("10." + (i >> 16) + "." + ((i >> 8) & 255) + "." + (i & 255));

        assertTrue(big.tracked() <= UploadRateLimiter.MAX_TRACKED + 1);
        assertEquals(OptionalLong.of(UploadRateLimiter.FULL_RETRY_SECONDS), big.acquire("192.168.0.1"));

        // Once the windows expire the sweep makes room again
        clock.now = clock.now.plus(Duration.ofHours(1));
        assertTrue(big.acquire("192.168.0.1").isEmpty());
    }
}
