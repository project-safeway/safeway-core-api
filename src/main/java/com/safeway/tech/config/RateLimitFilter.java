package com.safeway.tech.config;

import io.github.bucket4j.TimeMeter;
import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.util.Objects;

public class RateLimitFilter implements Filter {

    private final RateLimitStore store;
    private final boolean trustForwardHeaders;

    public RateLimitFilter() {
        this(new InMemoryRateLimitStore(), false);
    }

    public RateLimitFilter(boolean trustForwardHeaders) {
        this(new InMemoryRateLimitStore(), trustForwardHeaders);
    }

    public RateLimitFilter(RateLimitStore store, boolean trustForwardHeaders) {
        this.store = Objects.requireNonNull(store);
        this.trustForwardHeaders = trustForwardHeaders;
    }

    RateLimitFilter(int maxBuckets, TimeMeter timeMeter) {
        this(new InMemoryRateLimitStore(maxBuckets, timeMeter), false);
    }

    RateLimitFilter(int maxBuckets, TimeMeter timeMeter, boolean trustForwardHeaders) {
        this(new InMemoryRateLimitStore(maxBuckets, timeMeter), trustForwardHeaders);
    }

    @Override
    public void doFilter(ServletRequest servletRequest, ServletResponse servletResponse, FilterChain chain) throws IOException, ServletException {
        HttpServletRequest httpRequest = (HttpServletRequest) servletRequest;
        HttpServletResponse httpResponse = (HttpServletResponse) servletResponse;

        String key = buildBucketKey(httpRequest);

        if (store.tryConsume(key)) {
            chain.doFilter(servletRequest, servletResponse);
        } else {
            httpResponse.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            httpResponse.setContentType("application/json");
            httpResponse.getWriter().write(
                    "{\"error\": \"Too many requests. Please try again later.\"}"
            );
        }
    }

    private String buildBucketKey(HttpServletRequest request) {
        String ip = resolveClientIp(request);
        String uri = request.getRequestURI();
        if (uri == null || uri.isBlank()) {
            return ip;
        }
        return ip + "|" + normalizeRouteGroup(uri);
    }

    private String normalizeRouteGroup(String uri) {
        if (uri.startsWith("/guardian-invitations/public/")) {
            return "/guardian-invitations/public";
        }
        return uri;
    }

    String resolveClientIp(HttpServletRequest request) {
        if (trustForwardHeaders) {
            String forwardedFor = request.getHeader("X-Forwarded-For");
            if (forwardedFor != null && !forwardedFor.isBlank()) {
                String firstIp = forwardedFor.split(",")[0].trim();
                if (!firstIp.isEmpty()) {
                    return firstIp;
                }
            }
            String realIp = request.getHeader("X-Real-IP");
            if (realIp != null && !realIp.isBlank()) {
                return realIp.trim();
            }
        }
        return request.getRemoteAddr();
    }
}
