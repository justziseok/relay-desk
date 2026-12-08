package com.relaydesk.auth.application;

import com.relaydesk.auth.application.dto.IssuedTokens;
import com.relaydesk.auth.application.port.RefreshTokenStore;
import com.relaydesk.auth.application.util.TokenIssuer;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.auth.domain.member.Member;
import com.relaydesk.auth.domain.member.MemberRepository;
import com.relaydesk.common.error.BusinessException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 쓴 리프레시 토큰은 지우고 새 토큰을 줍니다. 역할·부서가 바뀌었으면 새 액세스 토큰에 반영됩니다. */
@Service
public class RefreshTokenUseCase {
    private final RefreshTokenStore refreshTokens;
    private final MemberRepository members;
    private final TokenIssuer tokens;

    public RefreshTokenUseCase(RefreshTokenStore refreshTokens, MemberRepository members, TokenIssuer tokens) {
        this.refreshTokens = refreshTokens;
        this.members = members;
        this.tokens = tokens;
    }

    @Transactional(readOnly = true)
    public IssuedTokens execute(String refreshToken) {
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(AuthError.REFRESH_TOKEN_INVALID);
        }
        long memberId = refreshTokens.consume(refreshToken)
                .orElseThrow(() -> new BusinessException(AuthError.REFRESH_TOKEN_INVALID));
        Member member = members.findById(memberId)
                .orElseThrow(() -> new BusinessException(AuthError.REFRESH_TOKEN_INVALID));
        member.ensureCanLogIn();
        return tokens.issue(member);
    }
}
