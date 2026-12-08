package com.relaydesk.auth.adapter.redis;

import static org.assertj.core.api.Assertions.assertThat;
import java.time.Duration;
import java.util.Set;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class RedisRefreshTokenStoreTest {
    private static final String TOKEN = "3f1c2a9e-7b4d-4e8a-9c1f-0d2b6a5e8f71";

    @Container
    static GenericContainer<?> redisContainer = new GenericContainer<>("redis:7.4").withExposedPorts(6379);

    static LettuceConnectionFactory connections;
    static StringRedisTemplate redis;

    RedisRefreshTokenStore store;

    @BeforeAll
    static void connect() {
        connections = new LettuceConnectionFactory(redisContainer.getHost(), redisContainer.getMappedPort(6379));
        connections.afterPropertiesSet();
        redis = new StringRedisTemplate(connections);
    }

    @AfterAll
    static void disconnect() {
        connections.destroy();
    }

    @BeforeEach
    void setUp() {
        redis.getConnectionFactory().getConnection().serverCommands().flushAll();
        store = new RedisRefreshTokenStore(redis);
    }

    @Test
    @DisplayName("Redis 키와 값 어디에도 토큰 원문이 없고, 키는 refresh:{SHA-256 hex}다")
    void storesOnlyHash() {
        store.save(TOKEN, 42L, Duration.ofDays(14));

        Set<String> keys = redis.keys("*");
        assertThat(keys).hasSize(1);
        String key = keys.iterator().next();
        assertThat(key).doesNotContain(TOKEN).matches("refresh:[0-9a-f]{64}");
        assertThat(redis.opsForValue().get(key)).isEqualTo("42").doesNotContain(TOKEN);
        assertThat(redis.getExpire(key)).isPositive();
    }

    @Test
    @DisplayName("원문 토큰으로 한 번만 꺼낼 수 있다")
    void consumeOnce() {
        store.save(TOKEN, 42L, Duration.ofDays(14));

        assertThat(store.consume(TOKEN)).contains(42L);
        assertThat(store.consume(TOKEN)).isEmpty();
    }

    @Test
    @DisplayName("다른 토큰이나 해시 값 자체로는 꺼낼 수 없다")
    void hashIsNotAToken() {
        store.save(TOKEN, 42L, Duration.ofDays(14));
        String hash = redis.keys("*").iterator().next().substring("refresh:".length());

        assertThat(store.consume("other-token")).isEmpty();
        assertThat(store.consume(hash)).isEmpty();
    }

    @Test
    @DisplayName("지운 토큰은 꺼낼 수 없다")
    void deleteRemoves() {
        store.save(TOKEN, 42L, Duration.ofDays(14));

        store.delete(TOKEN);

        assertThat(store.consume(TOKEN)).isEmpty();
        assertThat(redis.keys("*")).isEmpty();
    }
}
