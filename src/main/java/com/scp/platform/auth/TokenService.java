package com.scp.platform.auth;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Backs both refresh tokens and the access-token blacklist with Redis (already in the
 * stack for the published-template cache — see RedisConfig) rather than a new table, since
 * both are naturally TTL-bound and don't need relational queries.
 *
 * Refresh tokens are opaque random strings, not JWTs — they carry no claims of their own,
 * so there's nothing to leak if intercepted and nothing to verify but "does this key exist
 * in Redis." Each one is single-use (rotated on every refresh): consuming a token deletes
 * it immediately, so a stolen-then-replayed refresh token fails the moment the legitimate
 * client uses theirs.
 */
@Component
public class TokenService {

    private static final String REFRESH_KEY_PREFIX = "auth:refresh:";
    private static final String BLACKLIST_KEY_PREFIX = "auth:blacklist:";

    private final StringRedisTemplate redisTemplate;
    private final long refreshTokenTtlDays;

    public TokenService(
            StringRedisTemplate redisTemplate,
            @Value("${scp.jwt.refresh-token-ttl-days}") long refreshTokenTtlDays) {
        this.redisTemplate = redisTemplate;
        this.refreshTokenTtlDays = refreshTokenTtlDays;
    }

    public String issueRefreshToken(Long userId) {
        String token = UUID.randomUUID().toString();
        redisTemplate.opsForValue().set(
                REFRESH_KEY_PREFIX + token, userId.toString(), Duration.ofDays(refreshTokenTtlDays));
        return token;
    }

    /** Single-use: a valid token is deleted the moment it's read, whether or not the caller uses the result. */
    public Optional<Long> consumeRefreshToken(String token) {
        String key = REFRESH_KEY_PREFIX + token;
        String userId = redisTemplate.opsForValue().get(key);
        if (userId == null) {
            return Optional.empty();
        }
        redisTemplate.delete(key);
        return Optional.of(Long.valueOf(userId));
    }

    public void revokeRefreshToken(String token) {
        redisTemplate.delete(REFRESH_KEY_PREFIX + token);
    }

    /** TTL matches the token's own remaining lifetime — no reason to keep a blacklist entry past that. */
    public void blacklistAccessToken(String jti, Instant expiresAt) {
        long ttlSeconds = Duration.between(Instant.now(), expiresAt).getSeconds();
        if (ttlSeconds > 0) {
            redisTemplate.opsForValue().set(BLACKLIST_KEY_PREFIX + jti, "1", Duration.ofSeconds(ttlSeconds));
        }
    }

    public boolean isAccessTokenBlacklisted(String jti) {
        return Boolean.TRUE.equals(redisTemplate.hasKey(BLACKLIST_KEY_PREFIX + jti));
    }
}
