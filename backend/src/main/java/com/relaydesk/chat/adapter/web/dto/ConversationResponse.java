package com.relaydesk.chat.adapter.web.dto;

import com.relaydesk.chat.application.dto.ConversationSummary;
import java.time.Instant;

public record ConversationResponse(long id, String title, Instant createdAt) {
    public static ConversationResponse from(ConversationSummary summary) {
        return new ConversationResponse(summary.id(), summary.title(), summary.createdAt());
    }
}
