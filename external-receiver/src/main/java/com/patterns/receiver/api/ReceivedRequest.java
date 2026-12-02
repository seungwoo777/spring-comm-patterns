package com.patterns.receiver.api;

import java.time.Instant;
import java.util.Map;

public record ReceivedRequest(
        Instant receivedAt,
        String path,
        Map<String, String> headers,
        String body,
        int respondedStatus
) {
}
