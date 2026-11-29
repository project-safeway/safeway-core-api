package com.safeway.tech.config;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RedisRateLimitStoreTest {

    @Mock
    private StringRedisTemplate redisTemplate;

    @Mock
    private RateLimitStore fallbackStore;

    private Clock fixedClock;
    private RedisRateLimitStore store;

    @BeforeEach
    void setUp() {
        fixedClock = Clock.fixed(Instant.parse("2026-10-22T21:15:00Z"), ZoneOffset.UTC);
        store = new RedisRateLimitStore(redisTemplate, fallbackStore, fixedClock);
    }

    @Test
    void allowsRequestWhenRedisLuaScriptReturnsOne() {
        String key = "10.0.0.1|/auth/login";
        when(redisTemplate.execute(
                any(RedisScript.class),
                eq(List.of(RedisRateLimitStore.KEY_PREFIX + key)),
                eq("5"),
                eq("10"),
                eq("60000"),
                eq(String.valueOf(fixedClock.millis())),
                eq("60000")
        )).thenReturn(1L);

        assertThat(store.tryConsume(key)).isTrue();
        verifyNoInteractions(fallbackStore);
    }

    @Test
    void rejectsRequestWhenRedisLuaScriptReturnsZero() {
        String key = "10.0.0.1|/auth/login";
        when(redisTemplate.execute(
                any(RedisScript.class),
                eq(List.of(RedisRateLimitStore.KEY_PREFIX + key)),
                any(), any(), any(), any(), any()
        )).thenReturn(0L);

        assertThat(store.tryConsume(key)).isFalse();
        verifyNoInteractions(fallbackStore);
    }

    @Test
    void fallsBackToInMemoryStoreWhenRedisIsUnavailable() {
        String key = "10.0.0.1|/auth/login";
        when(redisTemplate.execute(
                any(RedisScript.class),
                eq(List.of(RedisRateLimitStore.KEY_PREFIX + key)),
                any(), any(), any(), any(), any()
        )).thenThrow(new RedisConnectionFailureException("Connection refused"));
        when(fallbackStore.tryConsume(key)).thenReturn(true);

        assertThat(store.tryConsume(key)).isTrue();
        verify(fallbackStore).tryConsume(key);
    }

    @Test
    void filterDelegatesNormalizedKeyToConfiguredStore() throws Exception {
        RateLimitStore customStore = mock(RateLimitStore.class);
        when(customStore.tryConsume("203.0.113.5|/guardian-invitations/public")).thenReturn(false);

        RateLimitFilter filter = new RateLimitFilter(customStore, true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("10.0.0.1");
        request.addHeader("X-Forwarded-For", "203.0.113.5");
        request.setRequestURI("/guardian-invitations/public/abc-123");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response, (req, res) -> res.getWriter().write("ok"));

        assertThat(response.getStatus()).isEqualTo(429);
        verify(customStore).tryConsume("203.0.113.5|/guardian-invitations/public");
    }

    @Test
    @SuppressWarnings("unchecked")
    void filterConfigSelectsRedisStoreWhenTemplatePresentAndInMemoryOtherwise() {
        FilterConfig filterConfig = new FilterConfig();

        ObjectProvider<StringRedisTemplate> presentProvider = mock(ObjectProvider.class);
        when(presentProvider.getIfAvailable()).thenReturn(redisTemplate);
        assertThat(filterConfig.rateLimitStore(presentProvider)).isInstanceOf(RedisRateLimitStore.class);

        ObjectProvider<StringRedisTemplate> absentProvider = mock(ObjectProvider.class);
        when(absentProvider.getIfAvailable()).thenReturn(null);
        assertThat(filterConfig.rateLimitStore(absentProvider)).isInstanceOf(InMemoryRateLimitStore.class);
    }
}
