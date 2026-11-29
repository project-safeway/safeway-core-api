package com.safeway.tech.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class FilterConfig {

    @Value("${safeway.rate-limit.trust-forward-headers:false}")
    private boolean trustForwardHeaders;

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilter() {
        FilterRegistrationBean<RateLimitFilter> registrationBean = new FilterRegistrationBean<>();

        registrationBean.setFilter(new RateLimitFilter(trustForwardHeaders));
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

