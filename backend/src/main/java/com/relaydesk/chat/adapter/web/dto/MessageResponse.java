package com.relaydesk.chat.adapter.web.dto;

import com.relaydesk.chat.application.dto.MessageView;
import com.relaydesk.chat.domain.MessageRole;
import java.time.Instant;

public record MessageResponse(
        long id, MessageRole role, String content, Long modelId, int inputTokens, int outputTokens,
        Instant createdAt) {
    public static MessageResponse from(MessageView view) {
        return new MessageResponse(view.id(), view.role(), view.content(), view.modelId(), view.inputTokens(),
                view.outputTokens(), view.createdAt());
    }
}
