package com.hrms.gateway.ratelimit;

import java.time.Clock;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.ReactiveStringRedisTemplate;
import reactor.core.publisher.Mono;

/**
 * Fixed-window counter in Redis, shared by all gateway instances: {@code INCR rl:<key>:<window>} and
 * an expiry on first use. If Redis is unreachable the request is allowed (fail open) and logged, so
 * a cache outage never takes the whole product down.
 */
public class RedisRateLimitStore implements RateLimitStore {

    private static final Logger log = LoggerFactory.getLogger(RedisRateLimitStore.class);

    private final ReactiveStringRedisTemplate redis;
    private final int limit;
    private final Duration window;
    private final Clock clock;

    public RedisRateLimitStore(ReactiveStringRedisTemplate redis, int limit, Duration window, Clock clock) {
        this.redis = redis;
        this.limit = limit;
        this.window = window;
        this.clock = clock;
    }

    @Override
    public Mono<Decision> consume(String key) {
        long now = clock.millis();
        long windowMillis = window.toMillis();
        long windowIndex = now / windowMillis;
        long retryAfter = Math.max(1, ((windowIndex + 1) * windowMillis - now + 999) / 1000);
        String redisKey = "rl:" + key + ":" + windowIndex;
        return redis.opsForValue()
                .increment(redisKey)
                .flatMap(count -> (count == 1 ? redis.expire(redisKey, window.plusSeconds(1)) : Mono.just(true))
                        .thenReturn(count))
                .map(count -> new Decision(count <= limit, limit, (int) Math.max(0, limit - count), retryAfter))
                .onErrorResume(e -> {
                    log.warn("Rate limit store unavailable, allowing request: {}", e.toString());
                    return Mono.just(new Decision(true, limit, limit, retryAfter));
                });
    }
}
