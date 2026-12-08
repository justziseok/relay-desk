package com.relaydesk.chat.application.dto;

import java.time.Instant;

public record ConversationSummary(long id, String title, Instant createdAt) {
}
