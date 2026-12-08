package com.relaydesk.auth.application.util;

import com.relaydesk.auth.application.dto.IssuedTokens;
import com.relaydesk.auth.application.port.RefreshTokenStore;
import com.relaydesk.auth.config.AuthProperties;
import com.relaydesk.auth.domain.member.Member;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

/** 로그인과 재발급이 함께 씁니다. 액세스 토큰(JWT)과 새 리프레시 토큰을 한 쌍으로 만듭니다. */
@Component
public class TokenIssuer {
    private final JwtEncoder encoder;
    private final RefreshTokenStore refreshTokens;
    private final AuthProperties properties;
    private final Clock clock;

    public TokenIssuer(JwtEncoder encoder, RefreshTokenStore refreshTokens, AuthProperties properties, Clock clock) {
        this.encoder = encoder;
        this.refreshTokens = refreshTokens;
        this.properties = properties;
        this.clock = clock;
    }

    public IssuedTokens issue(Member member) {
        Instant now = clock.instant();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject(String.valueOf(member.getId()))
                .issuedAt(now)
                .expiresAt(now.plus(properties.accessTokenTtl()))
                .claim("role", member.getRole().name())
                .claim("dept", member.getDepartmentId())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String accessToken = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        String refreshToken = UUID.randomUUID().toString();
        refreshTokens.save(refreshToken, member.getId(), properties.refreshTokenTtl());
        return new IssuedTokens(accessToken, properties.accessTokenTtl().toSeconds(), refreshToken);
    }
}
