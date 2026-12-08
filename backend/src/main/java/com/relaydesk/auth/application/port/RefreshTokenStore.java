package com.relaydesk.auth.application.port;

import java.time.Duration;
import java.util.Optional;

/** 리프레시 토큰 → memberId. 한 번 쓰면 사라집니다. */
public interface RefreshTokenStore {
    void save(String token, long memberId, Duration ttl);

    /** 읽으면서 지웁니다. 같은 토큰으로 두 번 부르면 두 번째는 비어 있습니다. */
    Optional<Long> consume(String token);

    void delete(String token);
}
