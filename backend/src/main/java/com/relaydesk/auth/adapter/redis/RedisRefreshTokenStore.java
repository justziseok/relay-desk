package com.relaydesk.auth.adapter.redis;

import com.relaydesk.auth.application.port.RefreshTokenStore;
import java.time.Duration;
import java.util.Optional;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** refresh:{token} → memberId. GETDEL로 읽으면서 지우므로 동시에 두 번 써도 한 번만 성공합니다. */
@Component
public class RedisRefreshTokenStore implements RefreshTokenStore {
    private static final String PREFIX = "refresh:";

    private final StringRedisTemplate redis;

    public RedisRefreshTokenStore(StringRedisTemplate redis) {
        this.redis = redis;
    }

    @Override
    public void save(String token, long memberId, Duration ttl) {
        redis.opsForValue().set(PREFIX + token, String.valueOf(memberId), ttl);
    }

    @Override
    public Optional<Long> consume(String token) {
        return Optional.ofNullable(redis.opsForValue().getAndDelete(PREFIX + token)).map(Long::valueOf);
    }

    @Override
    public void delete(String token) {
        redis.delete(PREFIX + token);
    }
}
