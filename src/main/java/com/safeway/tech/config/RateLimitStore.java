package com.safeway.tech.config;

@FunctionalInterface
public interface RateLimitStore {

    boolean tryConsume(String key);
}
