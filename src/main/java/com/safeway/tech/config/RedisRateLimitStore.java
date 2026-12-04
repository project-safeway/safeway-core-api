package com.safeway.tech.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;

import java.time.Clock;
import java.util.List;
import java.util.Objects;

@Slf4j
public class RedisRateLimitStore implements RateLimitStore {

    static final String KEY_PREFIX = "safeway:rate-limit:";
    private static final long TTL_MS = InMemoryRateLimitStore.REFILL_PERIOD.toMillis();
    private static final String TOKEN_BUCKET_LUA = """
            local key = KEYS[1]
            local capacity = tonumber(ARGV[1])
            local refillTokens = tonumber(ARGV[2])
            local refillPeriodMs = tonumber(ARGV[3])
            local nowMs = tonumber(ARGV[4])
            local ttlMs = tonumber(ARGV[5])

            local state = redis.call('HMGET', key, 'tokens', 'last_refill_ms')
            local tokens = tonumber(state[1])
            local lastRefillMs = tonumber(state[2])

            if tokens == nil or lastRefillMs == nil then
                tokens = capacity
                lastRefillMs = nowMs
            else
                local elapsed = math.max(0, nowMs - lastRefillMs)
                local refilled = math.floor((elapsed * refillTokens) / refillPeriodMs)
                if refilled > 0 then
                    tokens = math.min(capacity, tokens + refilled)
                    if tokens == capacity then
                        lastRefillMs = nowMs
                    else
                        lastRefillMs = lastRefillMs + math.floor((refilled * refillPeriodMs) / refillTokens)
                    end
                end
            end

            local allowed = 0
            if tokens >= 1 then
                tokens = tokens - 1
                allowed = 1
            end

            redis.call('HSET', key, 'tokens', tokens, 'last_refill_ms', lastRefillMs)
            redis.call('PEXPIRE', key, ttlMs)
            return allowed
            """;

    private static final DefaultRedisScript<Long> SCRIPT = createScript();

    private final StringRedisTemplate redisTemplate;
    private final RateLimitStore fallbackStore;
    private final Clock clock;

    public RedisRateLimitStore(StringRedisTemplate redisTemplate, RateLimitStore fallbackStore) {
        this(redisTemplate, fallbackStore, Clock.systemUTC());
    }

    RedisRateLimitStore(StringRedisTemplate redisTemplate, RateLimitStore fallbackStore, Clock clock) {
        this.redisTemplate = Objects.requireNonNull(redisTemplate);
        this.fallbackStore = Objects.requireNonNull(fallbackStore);
        this.clock = Objects.requireNonNull(clock);
    }

    @Override
    public boolean tryConsume(String key) {
        try {
            Long allowed = redisTemplate.execute(
                    SCRIPT,
                    List.of(KEY_PREFIX + key),
                    String.valueOf(InMemoryRateLimitStore.CAPACITY),
                    String.valueOf(InMemoryRateLimitStore.REFILL_TOKENS),
                    String.valueOf(InMemoryRateLimitStore.REFILL_PERIOD.toMillis()),
                    String.valueOf(clock.millis()),
                    String.valueOf(TTL_MS)
            );
            return Long.valueOf(1L).equals(allowed);
        } catch (RuntimeException ex) {
            log.warn("Redis rate-limit store unavailable; falling back to in-memory store: {}", ex.getMessage());
            return fallbackStore.tryConsume(key);
        }
    }

    private static DefaultRedisScript<Long> createScript() {
        DefaultRedisScript<Long> script = new DefaultRedisScript<>();
        script.setScriptText(TOKEN_BUCKET_LUA);
        script.setResultType(Long.class);
        return script;
    }
}
