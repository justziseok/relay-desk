package com.relaydesk.chat.application.dto;

public record DeleteConversationCommand(long memberId, long conversationId) {
}
