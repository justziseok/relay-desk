package com.relaydesk.chat.adapter.persistence;

import com.relaydesk.chat.domain.Message;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MessageJpaRepository extends JpaRepository<Message, Long> {
    List<Message> findByConversationIdOrderByIdDesc(long conversationId, Pageable limit);

    List<Message> findByConversationIdAndIdLessThanOrderByIdDesc(long conversationId, long beforeId, Pageable limit);
}
