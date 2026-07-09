package com.scp.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.JwtException;
import org.junit.jupiter.api.Test;

/**
 * JwtAuthenticationFilter trusts whatever this class hands back as the caller's identity
 * and role — a bug here is a full authentication/authorization bypass, not just a wrong
 * answer, so both the happy path and tamper/expiry rejection are covered.
 */
class JwtTokenProviderTest {

    private static final String SECRET = "test-secret-key-at-least-32-bytes-long-for-hs256!!";

    @Test
    void generatedTokenParsesBackToTheSameUserIdentity() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 60);
        User user = new User("editor@test.com", "hashed", UserRole.EDITOR);
        setId(user, 42L);

        AuthTokenResponse token = provider.generateToken(user);
        Claims claims = provider.parseClaims(token.accessToken());

        assertThat(claims.getSubject()).isEqualTo("42");
        assertThat(claims.get("email", String.class)).isEqualTo("editor@test.com");
        assertThat(claims.get("role", String.class)).isEqualTo("EDITOR");
        assertThat(token.tokenType()).isEqualTo("Bearer");
        assertThat(token.expiresInSeconds()).isEqualTo(60 * 60);
    }

    @Test
    void tokenSignedWithADifferentSecretIsRejected() {
        JwtTokenProvider issuer = new JwtTokenProvider(SECRET, 60);
        JwtTokenProvider verifier = new JwtTokenProvider("a-completely-different-secret-of-32-bytes+", 60);
        User user = new User("editor@test.com", "hashed", UserRole.EDITOR);
        setId(user, 1L);

        AuthTokenResponse token = issuer.generateToken(user);

        assertThatThrownBy(() -> verifier.parseClaims(token.accessToken()))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void tamperedTokenIsRejected() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 60);
        User user = new User("editor@test.com", "hashed", UserRole.EDITOR);
        setId(user, 1L);
        String token = provider.generateToken(user).accessToken();

        String tampered = token.substring(0, token.length() - 1) + (token.endsWith("a") ? "b" : "a");

        assertThatThrownBy(() -> provider.parseClaims(tampered))
                .isInstanceOf(JwtException.class);
    }

    @Test
    void expiredTokenIsRejected() {
        JwtTokenProvider provider = new JwtTokenProvider(SECRET, 0);
        User user = new User("editor@test.com", "hashed", UserRole.EDITOR);
        setId(user, 1L);
        String token = provider.generateToken(user).accessToken();

        assertThatThrownBy(() -> provider.parseClaims(token))
                .isInstanceOf(ExpiredJwtException.class);
    }

    private void setId(User user, Long id) {
        try {
            var field = User.class.getDeclaredField("id");
            field.setAccessible(true);
            field.set(user, id);
        } catch (ReflectiveOperationException e) {
            throw new RuntimeException(e);
        }
    }
}
