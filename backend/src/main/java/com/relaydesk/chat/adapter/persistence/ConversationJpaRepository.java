package com.relaydesk.chat.adapter.persistence;

import com.relaydesk.chat.domain.Conversation;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ConversationJpaRepository extends JpaRepository<Conversation, Long> {
    List<Conversation> findByMemberIdAndDeletedAtIsNullOrderByIdDesc(long memberId, Pageable limit);

    List<Conversation> findByMemberIdAndDeletedAtIsNullAndIdLessThanOrderByIdDesc(
            long memberId, long beforeId, Pageable limit);
}
