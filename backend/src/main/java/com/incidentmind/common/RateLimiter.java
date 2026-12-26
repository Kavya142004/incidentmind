package com.incidentmind.common;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Counts attempts in memory. This is enough because the application runs as one process. */
@Component
public class RateLimiter {

    private static final Duration WINDOW = Duration.ofMinutes(1);
    private final ConcurrentHashMap<String, Deque<Long>> attempts = new ConcurrentHashMap<>();
    private final Clock clock = Clock.systemUTC();

    public void check(String key, int perMinute) {
        long now = clock.millis();
        if (attempts.size() > 10_000) { // forget old keys, so the memory cannot be filled
            attempts.values().removeIf(times -> isOld(times.peekLast(), now));
        }
        Deque<Long> times = attempts.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (times) {
            while (!times.isEmpty() && isOld(times.peekFirst(), now)) {
                times.pollFirst();
            }
            if (times.size() >= perMinute) {
                throw new ApiException(HttpStatus.TOO_MANY_REQUESTS, "Too many attempts. Wait a minute.");
            }
            times.addLast(now);
        }
    }

    private static boolean isOld(Long time, long now) {
        return time == null || time < now - WINDOW.toMillis();
    }
}
