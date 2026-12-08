package com.relaydesk.auth.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberReviewTest {
    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    private Member pending() {
        return Member.signUp("kim@example.com", "hash", "김직원", 1L, NOW);
    }

    @Test
    @DisplayName("APPROVE 결정은 PENDING을 ACTIVE로 바꾼다")
    void approve() {
        Member member = pending();

        member.review(SignUpDecision.APPROVE, NOW);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.getApprovedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("REJECT 결정은 PENDING을 REJECTED로 바꾼다")
    void reject() {
        Member member = pending();

        member.review(SignUpDecision.REJECT, NOW);

        assertThat(member.getStatus()).isEqualTo(MemberStatus.REJECTED);
        assertThat(member.getRejectedAt()).isEqualTo(NOW);
    }

    @Test
    @DisplayName("이미 결정된 회원에게 다시 결정하면 MEMBER_NOT_PENDING이다")
    void reviewTwice() {
        Member member = pending();
        member.review(SignUpDecision.APPROVE, NOW);

        for (SignUpDecision decision : SignUpDecision.values()) {
            assertThatThrownBy(() -> member.review(decision, NOW))
                    .isInstanceOfSatisfying(BusinessException.class,
                            e -> assertThat(e.getError()).isEqualTo(AuthError.MEMBER_NOT_PENDING));
        }
    }

    @Test
    @DisplayName("부서를 옮기면 departmentId만 바뀐다")
    void moveTo() {
        Member member = pending();

        member.moveTo(5L);

        assertThat(member.getDepartmentId()).isEqualTo(5L);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.PENDING);
    }
}
