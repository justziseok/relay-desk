package com.relaydesk.auth.adapter.web.util;

import com.relaydesk.auth.config.AuthProperties;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

/** 리프레시 토큰은 이 쿠키로만 주고받습니다. 자바스크립트가 읽지 못하고, /api/v1/auth 요청에만 실립니다. */
@Component
public class RefreshTokenCookie {
    public static final String NAME = "refreshToken";

    private final AuthProperties properties;

    public RefreshTokenCookie(AuthProperties properties) {
        this.properties = properties;
    }

    public String issue(String token) {
        return base(token).maxAge(properties.refreshTokenTtl()).build().toString();
    }

    public String expire() {
        return base("").maxAge(0).build().toString();
    }

    private static ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(true)
                .sameSite("Strict")
                .path("/api/v1/auth");
    }
}
