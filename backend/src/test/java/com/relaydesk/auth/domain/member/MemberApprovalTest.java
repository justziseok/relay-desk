package com.relaydesk.auth.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberApprovalTest {
    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    @Test
    @DisplayName("승인하면 ACTIVE와 승인 시각이 채워진 새 값이 나온다")
    void approveReturnsNewValue() {
        MemberApproval approved = MemberApproval.pending().approve(NOW);

        assertThat(approved.status()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(approved.approvedAt()).isEqualTo(NOW);
        assertThat(approved.rejectedAt()).isNull();
    }

    @Test
    @DisplayName("거절하면 REJECTED와 거절 시각이 채워진다")
    void rejectReturnsNewValue() {
        MemberApproval rejected = MemberApproval.pending().reject(NOW);

        assertThat(rejected.status()).isEqualTo(MemberStatus.REJECTED);
        assertThat(rejected.rejectedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("PENDING이 아니면 승인도 거절도 MEMBER_NOT_PENDING이다")
    void decidedCannotBeDecidedAgain() {
        MemberApproval approved = MemberApproval.pending().approve(NOW);

        assertThatThrownBy(() -> approved.approve(NOW)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(AuthError.MEMBER_NOT_PENDING);
        assertThatThrownBy(() -> approved.reject(NOW)).isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(AuthError.MEMBER_NOT_PENDING);
    }
}
