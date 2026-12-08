package com.relaydesk.chat.adapter.persistence;

import com.relaydesk.chat.application.dto.ConversationSummary;
import com.relaydesk.chat.application.port.ConversationReader;
import com.relaydesk.chat.domain.Conversation;
import com.relaydesk.chat.domain.ConversationRepository;
import com.relaydesk.common.pagination.KeysetPage;
import com.relaydesk.common.pagination.Slice;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

@Repository
public class ConversationPersistenceAdapter implements ConversationRepository, ConversationReader {
    private final ConversationJpaRepository jpa;

    public ConversationPersistenceAdapter(ConversationJpaRepository jpa) {
        this.jpa = jpa;
    }

    @Override
    public Conversation save(Conversation conversation) {
        return jpa.save(conversation);
    }

    @Override
    public Optional<Conversation> findById(long id) {
        return jpa.findById(id);
    }

    @Override
    public Slice<ConversationSummary> findVisible(long memberId, KeysetPage page) {
        Pageable limit = PageRequest.ofSize(page.size() + 1); // 한 건 더 읽어 다음 페이지가 있는지 봅니다
        List<Conversation> rows = page.beforeId() == null
                ? jpa.findByMemberIdAndDeletedAtIsNullOrderByIdDesc(memberId, limit)
                : jpa.findByMemberIdAndDeletedAtIsNullAndIdLessThanOrderByIdDesc(memberId, page.beforeId(), limit);
        List<ConversationSummary> summaries = rows.stream()
                .map(c -> new ConversationSummary(c.getId(), c.getTitle(), c.getCreatedAt()))
                .toList();
        return Slice.of(summaries, page.size(), ConversationSummary::id);
    }
}
