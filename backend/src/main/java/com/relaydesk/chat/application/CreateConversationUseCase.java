package com.relaydesk.chat.application;

import com.relaydesk.chat.application.dto.ConversationSummary;
import com.relaydesk.chat.application.dto.CreateConversationCommand;
import com.relaydesk.chat.domain.Conversation;
import com.relaydesk.chat.domain.ConversationRepository;
import java.time.Clock;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreateConversationUseCase {
    private final ConversationRepository conversations;
    private final Clock clock;

    public CreateConversationUseCase(ConversationRepository conversations, Clock clock) {
        this.conversations = conversations;
        this.clock = clock;
    }

    @Transactional
    public ConversationSummary execute(CreateConversationCommand command) {
        Conversation saved = conversations.save(
                Conversation.start(command.memberId(), command.title(), clock.instant()));
        return new ConversationSummary(saved.getId(), saved.getTitle(), saved.getCreatedAt());
    }
}
