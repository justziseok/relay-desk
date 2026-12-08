package com.relaydesk.chat.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ConversationTest {
    private static final Instant NOW = Instant.parse("2026-12-07T03:20:00Z");

    @Test
    @DisplayName("제목은 100자까지 되고 101자는 거절하며, 없으면 null로 둔다")
    void titleLength() {
        assertThatCode(() -> Conversation.start(1, "가".repeat(100), NOW)).doesNotThrowAnyException();
        assertThatThrownBy(() -> Conversation.start(1, "가".repeat(101), NOW))
                .isInstanceOf(IllegalArgumentException.class);
        assertThat(Conversation.start(1, null, NOW).getTitle()).isNull();
    }

    @Test
    @DisplayName("남의 대화는 CONVERSATION_NOT_FOUND")
    void otherMembersConversation() {
        Conversation conversation = Conversation.start(1, "t", NOW);

        assertThatThrownBy(() -> conversation.ensureVisibleTo(2)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(ChatError.CONVERSATION_NOT_FOUND);
        assertThatThrownBy(() -> conversation.delete(2, NOW)).isInstanceOf(BusinessException.class);
        assertThat(conversation.getDeletedAt()).isNull();
    }

    @Test
    @DisplayName("지우면 deletedAt이 채워지고 더는 보이지 않는다")
    void deleteHidesConversation() {
        Conversation conversation = Conversation.start(1, "t", NOW);

        conversation.delete(1, NOW.plusSeconds(5));

        assertThat(conversation.getDeletedAt()).isEqualTo(NOW.plusSeconds(5));
        assertThatThrownBy(() -> conversation.ensureVisibleTo(1)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(ChatError.CONVERSATION_NOT_FOUND);
    }

    @Test
    @DisplayName("이미 지운 대화를 다시 지우면 CONVERSATION_NOT_FOUND이고 삭제 시각은 그대로다")
    void deleteTwice() {
        Conversation conversation = Conversation.start(1, "t", NOW);
        conversation.delete(1, NOW);

        assertThatThrownBy(() -> conversation.delete(1, NOW.plusSeconds(60))).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(ChatError.CONVERSATION_NOT_FOUND);
        assertThat(conversation.getDeletedAt()).isEqualTo(NOW);
    }
}
