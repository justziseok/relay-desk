package com.relaydesk.chat.domain;

import com.relaydesk.common.error.BusinessException;
import java.util.Optional;

public interface ConversationRepository {
    Conversation save(Conversation conversation);

    Optional<Conversation> findById(long id);

    default Conversation getById(long id) {
        return findById(id).orElseThrow(() -> new BusinessException(ChatError.CONVERSATION_NOT_FOUND));
    }
}
