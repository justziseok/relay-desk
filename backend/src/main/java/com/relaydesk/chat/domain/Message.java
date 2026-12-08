package com.relaydesk.chat.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.time.Instant;

/** 대화와 따로 존재하는 애그리거트라 conversationId로만 참조합니다. 사용자 발화는 마스킹된 본문만 저장합니다. */
@Entity
@Table(indexes = @Index(name = "idx_message_conversation", columnList = "conversation_id, id"))
public class Message {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private long conversationId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private MessageRole role;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    private Long modelId;

    @Column(nullable = false)
    private int inputTokens;

    @Column(nullable = false)
    private int outputTokens;

    @Column(nullable = false)
    private Instant createdAt;

    protected Message() {
    }

    private Message(long conversationId, MessageRole role, String content, Long modelId, int in, int out, Instant now) {
        this.conversationId = conversationId;
        this.role = role;
        this.content = content;
        this.modelId = modelId;
        this.inputTokens = in;
        this.outputTokens = out;
        this.createdAt = now;
    }

    public static Message user(long conversationId, String maskedContent, Instant now) {
        return new Message(conversationId, MessageRole.USER, maskedContent, null, 0, 0, now);
    }

    public static Message assistant(long conversationId, long modelId, String text, int in, int out, Instant now) {
        return new Message(conversationId, MessageRole.ASSISTANT, text, modelId, in, out, now);
    }

    public Long getId() {
        return id;
    }

    public long getConversationId() {
        return conversationId;
    }

    public MessageRole getRole() {
        return role;
    }

    public String getContent() {
        return content;
    }

    public Long getModelId() {
        return modelId;
    }

    public int getInputTokens() {
        return inputTokens;
    }

    public int getOutputTokens() {
        return outputTokens;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
