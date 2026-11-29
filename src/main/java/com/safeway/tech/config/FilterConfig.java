package com.safeway.tech.config;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Slf4j
@Configuration
public class FilterConfig {

    @Value("${safeway.rate-limit.trust-forward-headers:false}")
    private boolean trustForwardHeaders;

    @Bean
    public RateLimitStore rateLimitStore(ObjectProvider<StringRedisTemplate> redisTemplateProvider) {
        InMemoryRateLimitStore inMemoryFallback = new InMemoryRateLimitStore();
        StringRedisTemplate redisTemplate = redisTemplateProvider.getIfAvailable();
        if (redisTemplate != null) {
            log.info("Configuring distributed Redis rate-limit store with in-memory fallback");
            return new RedisRateLimitStore(redisTemplate, inMemoryFallback);
        }
        log.info("Configuring in-memory rate-limit store (StringRedisTemplate unavailable)");
        return inMemoryFallback;
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilter(RateLimitStore rateLimitStore) {
        FilterRegistrationBean<RateLimitFilter> registrationBean = new FilterRegistrationBean<>();

        registrationBean.setFilter(new RateLimitFilter(rateLimitStore, trustForwardHeaders));
        registrationBean.addUrlPatterns(
                "/auth/v2/login",
                "/auth/login",
                "/auth/v2/forgot-password",
                "/auth/forgot-password",
                "/auth/v2/reset-password",
                "/auth/reset-password",
                "/guardian-invitations/public/*"
        );
        registrationBean.setOrder(1);
        registrationBean.setName("rateLimitFilter");

        return registrationBean;
    }
}
