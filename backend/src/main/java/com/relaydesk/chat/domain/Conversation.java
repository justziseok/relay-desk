package com.relaydesk.chat.domain;

import com.relaydesk.common.error.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 회원이 만든 대화입니다. 지우면 deletedAt만 채우고, 메시지와 사용량 기록은 남깁니다. */
@Entity
@Table(indexes = @Index(name = "idx_conversation_member", columnList = "member_id, deleted_at, id"))
public class Conversation {
    public static final int TITLE_MAX_LENGTH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long memberId;

    @Column(length = TITLE_MAX_LENGTH)
    private String title;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant deletedAt;

    protected Conversation() {
    }

    private Conversation(long memberId, String title, Instant now) {
        this.memberId = memberId;
        this.title = title;
        this.createdAt = now;
    }

    public static Conversation start(long memberId, String title, Instant now) {
        if (title != null && title.length() > TITLE_MAX_LENGTH) {
            throw new IllegalArgumentException("title은 " + TITLE_MAX_LENGTH + "자 이하여야 합니다");
        }
        return new Conversation(memberId, title, now);
    }

    /** 남의 대화와 지운 대화는 "없음"으로 답해서 대화가 있는지조차 알려 주지 않습니다. */
    public void ensureVisibleTo(long requesterId) {
        if (memberId != requesterId || deletedAt != null) {
            throw new BusinessException(ChatError.CONVERSATION_NOT_FOUND);
        }
    }

    public void delete(long requesterId, Instant now) {
        ensureVisibleTo(requesterId);
        this.deletedAt = now;
    }

    public Long getId() {
        return id;
    }

    public long getMemberId() {
        return memberId;
    }

    public String getTitle() {
        return title;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }
}
