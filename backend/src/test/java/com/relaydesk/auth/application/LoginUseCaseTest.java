package com.relaydesk.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import com.relaydesk.auth.application.dto.IssuedTokens;
import com.relaydesk.auth.application.dto.LoginCommand;
import com.relaydesk.auth.application.util.TokenIssuer;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.common.error.BusinessException;
import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

class LoginUseCaseTest {
    private final MemberRepository members = mock(MemberRepository.class);
    private final PasswordEncoder passwords = mock(PasswordEncoder.class);
    private final TokenIssuer tokens = mock(TokenIssuer.class);
    private final LoginUseCase useCase = new LoginUseCase(members, passwords, tokens);

    private final Member pending = Member.signUp("kim@example.com", "hash", "김직원", 1L, Instant.EPOCH);

    @Test
    @DisplayName("없는 이메일도 비밀번호 비교를 한 번 해서 응답 시간으로 가입 여부가 드러나지 않는다")
    void unknownEmailStillComparesPassword() {
        when(members.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> useCase.execute(new LoginCommand("nobody@example.com", "pw")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(AuthError.INVALID_CREDENTIALS));
        verify(passwords).matches(eq("pw"), anyString());
    }

    @Test
    @DisplayName("이메일은 대소문자를 무시하고 찾는다")
    void normalizesEmail() {
        when(members.findByEmail("kim@example.com")).thenReturn(Optional.of(pending));
        when(passwords.matches("pw", "hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(new LoginCommand(" Kim@Example.com", "pw")))
                .isInstanceOf(BusinessException.class);
        verify(members).findByEmail("kim@example.com");
    }

    @Test
    @DisplayName("비밀번호가 틀리면 승인 상태를 알리지 않고 INVALID_CREDENTIALS")
    void wrongPasswordHidesStatus() {
        when(members.findByEmail("kim@example.com")).thenReturn(Optional.of(pending));
        when(passwords.matches("wrong", "hash")).thenReturn(false);

        assertThatThrownBy(() -> useCase.execute(new LoginCommand("kim@example.com", "wrong")))
                .isInstanceOfSatisfying(BusinessException.class,
                        e -> assertThat(e.getError()).isEqualTo(AuthError.INVALID_CREDENTIALS));
        verify(tokens, never()).issue(any());
    }

    @Test
    @DisplayName("승인된 회원은 토큰을 받는다")
    void approvedMemberGetsTokens() {
        pending.approve(Instant.EPOCH);
        IssuedTokens issued = new IssuedTokens("access", 1800, "refresh");
        when(members.findByEmail("kim@example.com")).thenReturn(Optional.of(pending));
        when(passwords.matches("pw", "hash")).thenReturn(true);
        when(tokens.issue(pending)).thenReturn(issued);

        assertThat(useCase.execute(new LoginCommand("kim@example.com", "pw"))).isEqualTo(issued);
    }
}
