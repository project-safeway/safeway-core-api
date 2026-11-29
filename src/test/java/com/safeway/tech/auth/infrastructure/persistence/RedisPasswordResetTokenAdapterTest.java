package com.safeway.tech.auth.infrastructure.persistence;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RedisPasswordResetTokenAdapterTest {

    private Map<String, String> store;
    private RedisPasswordResetTokenAdapter adapter;

    @SuppressWarnings("unchecked")
    @BeforeEach
    void setUp() {
        store = new HashMap<>();
        StringRedisTemplate redisTemplate = mock(StringRedisTemplate.class);
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(redisTemplate.opsForValue()).thenReturn(ops);

        doAnswer(inv -> {
            store.put(inv.getArgument(0), inv.getArgument(1));
            return null;
        }).when(ops).set(anyString(), anyString(), any(Duration.class));

        when(ops.get(anyString())).thenAnswer(inv -> store.get(inv.getArgument(0)));
        when(redisTemplate.delete(anyString())).thenAnswer(inv -> store.remove(inv.getArgument(0)) != null);

        adapter = new RedisPasswordResetTokenAdapter(redisTemplate);
    }

    @Test
    void storesVerifiesAndConsumesCodeOnce() {
        Instant now = Instant.now();
        adapter.storeCode("driver@safeway.com", "hash-123", now.plusSeconds(900));

        assertTrue(adapter.verifyAndConsume("driver@safeway.com", "hash-123", now.plusSeconds(10)));
        assertFalse(adapter.verifyAndConsume("driver@safeway.com", "hash-123", now.plusSeconds(11)));
    }

    @Test
    void invalidatesCodeAfterFiveFailedAttempts() {
        Instant now = Instant.now();
        adapter.storeCode("driver@safeway.com", "hash-123", now.plusSeconds(900));

        for (int i = 0; i < 5; i++) {
            assertFalse(adapter.verifyAndConsume("driver@safeway.com", "wrong", now.plusSeconds(i + 1)));
        }

        assertFalse(adapter.verifyAndConsume("driver@safeway.com", "hash-123", now.plusSeconds(10)));
        assertTrue(store.isEmpty());
    }

    @Test
    void rejectsExpiredCodeAndDeletesKey() {
        Instant now = Instant.now();
        adapter.storeCode("driver@safeway.com", "hash-123", now.plusSeconds(60));

        assertFalse(adapter.verifyAndConsume("driver@safeway.com", "hash-123", now.plusSeconds(61)));
        assertTrue(store.isEmpty());
    }
}
