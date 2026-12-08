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

    @Test
    @DisplayName("다른 관리자가 역할을 바꾸면 새 역할이 된다")
    void changeRole() {
        Member member = pending();

        member.changeRole(MemberRole.DEPT_ADMIN, 99L);

        assertThat(member.getRole()).isEqualTo(MemberRole.DEPT_ADMIN);
    }

    @Test
    @DisplayName("자기 역할은 바꿀 수 없다")
    void cannotChangeOwnRole() throws Exception {
        Member member = pending();
        var id = Member.class.getDeclaredField("id");
        id.setAccessible(true);
        id.set(member, 7L);

        assertThatThrownBy(() -> member.changeRole(MemberRole.ADMIN, 7L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getError()).isEqualTo(AuthError.CANNOT_CHANGE_OWN_ROLE);
        assertThat(member.getRole()).isEqualTo(MemberRole.MEMBER);
    }
}
