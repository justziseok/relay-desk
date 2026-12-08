package com.relaydesk.auth.adapter.web.dto;

import com.relaydesk.auth.application.dto.IssuedTokens;

/** 리프레시 토큰은 넣지 않습니다. Set-Cookie로만 보냅니다. */
public record TokenResponse(String accessToken, long expiresIn) {
    public static TokenResponse from(IssuedTokens tokens) {
        return new TokenResponse(tokens.accessToken(), tokens.expiresInSeconds());
    }
}
