package com.safeway.tech.infra.messaging.outbox;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "safeway.outbox")
public class OutboxProperties {

    private int batchSize = 20;
    private int maxAttempts = 10;
    private long baseBackoffSeconds = 5L;
    private int retentionDays = 7;
}
