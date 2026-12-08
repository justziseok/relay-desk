package com.relaydesk.chat.adapter.web.dto;

import com.relaydesk.chat.application.dto.CreateConversationCommand;
import jakarta.validation.constraints.Size;

public record CreateConversationRequest(@Size(max = 100) String title) {
    public CreateConversationCommand toCommand(long memberId) {
        return new CreateConversationCommand(memberId, title);
    }
}
