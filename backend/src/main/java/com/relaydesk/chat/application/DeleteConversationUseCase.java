package com.relaydesk.chat.application;

import com.relaydesk.chat.application.dto.DeleteConversationCommand;
import com.relaydesk.chat.domain.ConversationRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class DeleteConversationUseCase {
    private final ConversationRepository conversations;
    private final Clock clock;

    public DeleteConversationUseCase(ConversationRepository conversations, Clock clock) {
        this.conversations = conversations;
        this.clock = clock;
    }

    @Transactional
    public void execute(DeleteConversationCommand command) {
        conversations.getById(command.conversationId()).delete(command.memberId(), clock.instant());
    }
}
