package com.relaydesk.auth.application;

import com.relaydesk.auth.application.port.RefreshTokenStore;
import org.springframework.stereotype.Service;

/** 쿠키가 없어도 성공합니다(멱등). 액세스 토큰은 만료까지 유효합니다. */
@Service
public class LogoutUseCase {
    private final RefreshTokenStore refreshTokens;

    public LogoutUseCase(RefreshTokenStore refreshTokens) {
        this.refreshTokens = refreshTokens;
    }

    public void execute(String refreshToken) {
        if (refreshToken != null && !refreshToken.isBlank()) {
            refreshTokens.delete(refreshToken);
        }
    }
}
