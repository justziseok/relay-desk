package com.relaydesk.auth.adapter.redis;

import com.relaydesk.auth.application.port.RefreshTokenStore;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.util.HexFormat;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * refresh:{SHA-256(token) hex} → memberId. Redis가 새거나 덤프돼도 쓸 수 있는 토큰 원문이 남지 않습니다.
 * GETDEL로 읽으면서 지우므로 동시에 두 번 써도 한 번만 성공합니다.
 */
@Component
public class RedisRefreshTokenStore implements RefreshTokenStore {
    private static final String PREFIX = "refresh:";

    private final StringRedisTemplate redis;

    public RedisRefreshTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void save(String token, long memberId, Duration ttl) {
        redis.opsForValue().set(key(token), String.valueOf(memberId), ttl);
    }

    @Override
    public Optional<Long> consume(String token) {
        return Optional.ofNullable(redis.opsForValue().getAndDelete(key(token))).map(Long::valueOf);
    }

    @Override
    public void delete(String token) {
        redis.delete(key(token));
    }

    // 토큰은 무작위 UUID라 추측할 수 없으므로 솔트 없는 SHA-256으로 충분합니다
    private static String key(String token) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(token.getBytes(StandardCharsets.UTF_8));
            return PREFIX + HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("SHA-256은 모든 JDK가 제공합니다", e);
        }
    }
}
