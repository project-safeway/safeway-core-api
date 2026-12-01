package com.safeway.tech.config;

import com.safeway.tech.infra.location.InMemoryVehicleLocationStore;
import com.safeway.tech.infra.location.RedisVehicleLocationStore;
import com.safeway.tech.infra.location.VehicleLocationStore;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

@Configuration
public class LiveLocationConfig {

    @Bean
    @ConditionalOnBean(StringRedisTemplate.class)
    public VehicleLocationStore redisVehicleLocationStore(StringRedisTemplate redisTemplate) {
        return new RedisVehicleLocationStore(redisTemplate);
    }

    @Bean
    @ConditionalOnMissingBean(VehicleLocationStore.class)
    public VehicleLocationStore inMemoryVehicleLocationStore() {
        return new InMemoryVehicleLocationStore();
    }
}
