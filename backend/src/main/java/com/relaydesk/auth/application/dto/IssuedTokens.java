package com.relaydesk.auth.application.dto;

/** refreshToken은 쿠키로만 내보냅니다. 응답 본문에 넣지 않습니다. */
public record IssuedTokens(String accessToken, long expiresInSeconds, String refreshToken) {
    @Override
    public String toString() {
        return "IssuedTokens[expiresInSeconds=" + expiresInSeconds + "]";
    }
}
