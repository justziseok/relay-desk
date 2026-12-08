package com.relaydesk.auth.domain.member;

import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import java.time.Instant;

/** 가입 승인 상태와 결정 시각입니다. 값이 바뀌면 새 값을 돌려주고, 상태 전이는 PENDING에서만 합니다. */
@Embeddable
public record MemberApproval(
        @Enumerated(EnumType.STRING) @Column(nullable = false, length = 20) MemberStatus status,
        Instant approvedAt,
        Instant rejectedAt) {

    public static MemberApproval pending() {
        return new MemberApproval(MemberStatus.PENDING, null, null);
    }

    public MemberApproval approve(Instant now) {
        requirePending();
        return new MemberApproval(MemberStatus.ACTIVE, now, rejectedAt);
    }

    public MemberApproval reject(Instant now) {
        requirePending();
        return new MemberApproval(MemberStatus.REJECTED, approvedAt, now);
    }

    public void ensureCanLogIn() {
        switch (status) {
            case PENDING -> throw new BusinessException(AuthError.MEMBER_NOT_APPROVED);
            case REJECTED -> throw new BusinessException(AuthError.MEMBER_REJECTED);
            case ACTIVE -> {
            }
        }
    }

    private void requirePending() {
        if (status != MemberStatus.PENDING) {
            throw new BusinessException(AuthError.MEMBER_NOT_PENDING);
        }
    }
}
