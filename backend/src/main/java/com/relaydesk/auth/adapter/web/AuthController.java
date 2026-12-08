package com.relaydesk.auth.adapter.web;

import com.relaydesk.auth.adapter.web.dto.LoginRequest;
import com.relaydesk.auth.adapter.web.dto.SignUpRequest;
import com.relaydesk.auth.adapter.web.dto.SignUpResponse;
import com.relaydesk.auth.adapter.web.dto.TokenResponse;
import com.relaydesk.auth.adapter.web.util.RefreshTokenCookie;
import com.relaydesk.auth.application.LoginUseCase;
import com.relaydesk.auth.application.LogoutUseCase;
import com.relaydesk.auth.application.RefreshTokenUseCase;
import com.relaydesk.auth.application.SignUpUseCase;
import com.relaydesk.auth.application.dto.IssuedTokens;
import com.relaydesk.auth.domain.AuthError;
import com.relaydesk.common.error.BusinessException;
import com.relaydesk.common.web.dto.ErrorResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.CookieValue;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/auth")
public class AuthController {
    private final SignUpUseCase signUp;
    private final LoginUseCase login;
    private final RefreshTokenUseCase refresh;
    private final LogoutUseCase logout;
    private final RefreshTokenCookie cookie;

    public AuthController(SignUpUseCase signUp, LoginUseCase login, RefreshTokenUseCase refresh,
            LogoutUseCase logout, RefreshTokenCookie cookie) {
        this.signUp = signUp;
        this.login = login;
        this.refresh = refresh;
        this.logout = logout;
        this.cookie = cookie;
    }

    @PostMapping("/signup")
    @ResponseStatus(HttpStatus.CREATED)
    public SignUpResponse signUp(@Valid @RequestBody SignUpRequest request) {
        return SignUpResponse.from(signUp.execute(request.toCommand()));
    }

    @PostMapping("/login")
    public ResponseEntity<TokenResponse> login(@Valid @RequestBody LoginRequest request) {
        return withRefreshCookie(login.execute(request.toCommand()));
    }

    /** 재발급에 실패하면 브라우저가 쓸모없는 쿠키를 계속 보내지 않도록 함께 지웁니다. */
    @PostMapping("/refresh")
    public ResponseEntity<?> refresh(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        try {
            return withRefreshCookie(refresh.execute(refreshToken));
        } catch (BusinessException e) {
            if (e.getError() != AuthError.REFRESH_TOKEN_INVALID) {
                throw e;
            }
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                    .header(HttpHeaders.SET_COOKIE, cookie.expire())
                    .body(new ErrorResponse(e.getError().name(), e.getMessage()));
        }
    }

    @PostMapping("/logout")
    public ResponseEntity<Void> logout(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken) {
        logout.execute(refreshToken);
        return ResponseEntity.noContent().header(HttpHeaders.SET_COOKIE, cookie.expire()).build();
    }

    private ResponseEntity<TokenResponse> withRefreshCookie(IssuedTokens tokens) {
        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie.issue(tokens.refreshToken()))
                .body(TokenResponse.from(tokens));
    }
}
