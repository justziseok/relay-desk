package com.relaydesk.chat.adapter.persistence;

import com.relaydesk.chat.application.dto.MessageView;
import com.relaydesk.chat.application.port.MessageReader;
import com.relaydesk.chat.domain.Message;
import com.relaydesk.chat.domain.MessageRepository;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;
import java.util.List;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public class MessagePersistenceAdapter implements MessageRepository, MessageReader {
    private final MessageJpaRepository jpa;

    public MessagePersistenceAdapter(MessageJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Message save(Message message) {
        return jpa.save(message);
    }

    @Override
    public Slice<MessageView> findByConversation(long conversationId, KeysetPage page) {
        Pageable limit = PageRequest.ofSize(page.size() + 1); // 한 건 더 읽어 다음 페이지가 있는지 봅니다
        List<Message> rows = page.beforeId() == null
                ? jpa.findByConversationIdOrderByIdDesc(conversationId, limit)
                : jpa.findByConversationIdAndIdLessThanOrderByIdDesc(conversationId, page.beforeId(), limit);
        List<MessageView> views = rows.stream()
                .map(m -> new MessageView(m.getId(), m.getRole(), m.getContent(), m.getModelId(),
                        m.getInputTokens(), m.getOutputTokens(), m.getCreatedAt()))
                .toList();
        return Slice.of(views, page.size(), MessageView::id);
    }
}
