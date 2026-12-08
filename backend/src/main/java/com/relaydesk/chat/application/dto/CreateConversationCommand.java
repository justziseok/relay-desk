package com.relaydesk.chat.application.dto;

public record CreateConversationCommand(long memberId, String title) {
}
