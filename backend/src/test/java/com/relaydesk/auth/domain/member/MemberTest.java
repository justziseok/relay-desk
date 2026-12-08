package com.relaydesk.auth.domain.member;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class MemberTest {
    private static final Instant NOW = Instant.parse("2026-12-08T00:00:00Z");

    private Member pending() {
        return Member.signUp(" Kim@Example.COM ", "hash", "김직원", 1L, NOW);
    }

    @Test
    @DisplayName("가입하면 PENDING, MEMBER 역할이고 이메일은 소문자로 정리된다")
    void signUpStartsPending() {
        Member member = pending();

        assertThat(member.getStatus()).isEqualTo(MemberStatus.PENDING);
        assertThat(member.getRole()).isEqualTo(MemberRole.MEMBER);
        assertThat(member.getEmail()).isEqualTo("kim@example.com");
    }

    @Test
    @DisplayName("PENDING 회원은 로그인할 수 없다")
    void pendingCannotLogIn() {
        assertThatThrownBy(() -> pending().ensureCanLogIn())
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(AuthError.MEMBER_NOT_APPROVED));
    }

    @Test
    @DisplayName("REJECTED 회원은 로그인할 수 없다")
    void rejectedCannotLogIn() {
        Member member = pending();
        member.reject(NOW);

        assertThatThrownBy(member::ensureCanLogIn)
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(AuthError.MEMBER_REJECTED));
    }

    @Test
    @DisplayName("승인된 회원은 로그인할 수 있다")
    void approvedCanLogIn() {
        Member member = pending();
        member.approve(NOW);

        member.ensureCanLogIn();

        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
    }

    @Test
    @DisplayName("PENDING이 아닌 회원은 다시 승인하거나 거절할 수 없다")
    void onlyPendingCanBeDecided() {
        Member member = pending();
        member.approve(NOW);

        assertThatThrownBy(() -> member.reject(NOW))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(AuthError.MEMBER_NOT_PENDING));
    }
}
