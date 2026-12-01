package com.safeway.tech.infra.push;

import java.util.Map;

public record ExpoPushMessage(
        String to,
        String title,
        String body,
        String sound,
        String channelId,
        Map<String, Object> data
) {
}
