package com.relaydesk.chat.application.service;

import com.relaydesk.chat.application.dto.ConversationSummary;
import com.relaydesk.chat.application.dto.MessageView;
import com.relaydesk.chat.application.port.ConversationReader;
import com.relaydesk.chat.application.port.MessageReader;
import com.relaydesk.chat.domain.ConversationRepository;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ConversationQueryService {
    private final ConversationRepository conversations;
    private final ConversationReader conversationReader;
    private final MessageReader messageReader;

    public ConversationQueryService(
            ConversationRepository conversations, ConversationReader conversationReader,
            MessageReader messageReader) {
        this.conversations = conversations;
        this.conversationReader = conversationReader;
        this.messageReader = messageReader;
    }

    public Slice<ConversationSummary> list(long memberId, KeysetPage page) {
        return conversationReader.findVisible(memberId, page);
    }

    public Slice<MessageView> messages(long memberId, long conversationId, KeysetPage page) {
        conversations.getById(conversationId).ensureVisibleTo(memberId);
        return messageReader.findByConversation(conversationId, page);
    }
}
