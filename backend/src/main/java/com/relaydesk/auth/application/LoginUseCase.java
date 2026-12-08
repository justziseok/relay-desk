package com.relaydesk.auth.application;

import com.relaydesk.auth.application.dto.IssuedTokens;
import com.relaydesk.auth.application.dto.LoginCommand;
import com.relaydesk.auth.application.util.TokenIssuer;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.common.error.BusinessException;
import java.util.Optional;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoginUseCase {
    // 없는 이메일에도 해시 비교를 한 번 해서, 응답 시간으로 가입 여부가 드러나지 않게 합니다
    private static final String UNKNOWN_MEMBER_HASH = "$2a$10$7EqJtq98hPqEX7fNZaFWoOhi5BWX4Z3l8zr0uJ8bA7sUZQJqv8Jn2";

    private final MemberRepository members;
    private final PasswordEncoder passwords;
    private final TokenIssuer tokens;

    public LoginUseCase(MemberRepository members, PasswordEncoder passwords, TokenIssuer tokens) {
        this.members = members;
        this.passwords = passwords;
        this.tokens = tokens;
    }

    /** 비밀번호를 먼저 확인합니다. 틀린 비밀번호로 승인 상태를 알아낼 수 없게 합니다. */
    @Transactional(readOnly = true)
    public IssuedTokens execute(LoginCommand command) {
        Optional<Member> found = members.findByEmail(Member.normalizeEmail(command.email()));
        String hash = found.map(Member::getPasswordHash).orElse(UNKNOWN_MEMBER_HASH);
        boolean matches = passwords.matches(command.password(), hash);
        if (found.isEmpty() || !matches) {
            throw new BusinessException(AuthError.INVALID_CREDENTIALS);
        }
        Member member = found.get();
        member.ensureCanLogIn();
        return tokens.issue(member);
    }
}
