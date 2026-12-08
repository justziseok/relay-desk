package com.relaydesk.chat.application.dto;

import com.relaydesk.chat.domain.MessageRole;
import java.time.Instant;

public record MessageView(
        long id, MessageRole role, String content, Long modelId, int inputTokens, int outputTokens,
        Instant createdAt) {
}
