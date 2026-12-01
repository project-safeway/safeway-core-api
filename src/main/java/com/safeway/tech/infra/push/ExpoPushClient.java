package com.safeway.tech.infra.push;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.time.Duration;
import java.util.List;

@Slf4j
@Component
public class ExpoPushClient {

    private static final int CONNECT_TIMEOUT_SECONDS = 3;
    private static final int READ_TIMEOUT_SECONDS = 5;

    private final boolean enabled;
    private final String expoUrl;
    private final RestClient restClient;

    public ExpoPushClient(
            @Value("${safeway.push.enabled:true}") boolean enabled,
            @Value("${safeway.push.expo-url:https://exp.host/--/api/v2/push/send}") String expoUrl) {
        this.enabled = enabled;
        this.expoUrl = expoUrl;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(Duration.ofSeconds(CONNECT_TIMEOUT_SECONDS));
        factory.setReadTimeout(Duration.ofSeconds(READ_TIMEOUT_SECONDS));
        this.restClient = RestClient.builder()
                .requestFactory(factory)
                .build();
    }

    public void send(List<ExpoPushMessage> messages) {
        if (!enabled || messages == null || messages.isEmpty()) {
            return;
        }
        restClient.post()
                .uri(expoUrl)
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .body(messages)
                .retrieve()
                .toBodilessEntity();
        log.debug("Sent {} Expo push notification(s)", messages.size());
    }
}
