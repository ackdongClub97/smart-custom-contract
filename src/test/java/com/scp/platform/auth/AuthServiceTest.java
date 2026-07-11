package com.scp.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import java.time.Instant;
import java.util.Date;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * login() intentionally throws the identical exception/message for "no such email" and
 * "wrong password" (see InvalidCredentialsException's javadoc) so a caller can't use the
 * error to enumerate which emails are registered — that behavior is asserted explicitly
 * below, not just the general "login fails" case. refresh()/logout() cover the token
 * rotation and blacklisting contract TokenService relies on callers to honor.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final PasswordEncoder REAL_ENCODER = new BCryptPasswordEncoder();

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    @Mock
    private TokenService tokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, REAL_ENCODER, jwtTokenProvider, tokenService);
    }

    @Test
    void registerHashesThePasswordBeforeSaving() {
        when(userRepository.existsByEmail("editor@test.com")).thenReturn(false);
        when(userRepository.save(any(User.class))).thenAnswer(invocation -> invocation.getArgument(0));

        User saved = authService.register("editor@test.com", "plaintext-password", UserRole.EDITOR);

        assertThat(saved.getPasswordHash()).isNotEqualTo("plaintext-password");
        assertThat(REAL_ENCODER.matches("plaintext-password", saved.getPasswordHash())).isTrue();
        assertThat(saved.getRole()).isEqualTo(UserRole.EDITOR);
    }

    @Test
    void registerRejectsADuplicateEmailWithoutTouchingTheRepository() {
        when(userRepository.existsByEmail("editor@test.com")).thenReturn(true);

        assertThatThrownBy(() -> authService.register("editor@test.com", "pw", UserRole.EDITOR))
                .isInstanceOf(EmailAlreadyExistsException.class);

        verify(userRepository, never()).save(any());
    }

    @Test
    void loginWithUnknownEmailFailsWithTheGenericMessage() {
        when(userRepository.findByEmail("nobody@test.com")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.login("nobody@test.com", "whatever"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("이메일 또는 비밀번호가 올바르지 않습니다.");
    }

    @Test
    void loginWithWrongPasswordFailsWithTheSameGenericMessageAsUnknownEmail() {
        User user = new User("editor@test.com", REAL_ENCODER.encode("correct-password"), UserRole.EDITOR);
        when(userRepository.findByEmail("editor@test.com")).thenReturn(Optional.of(user));

        assertThatThrownBy(() -> authService.login("editor@test.com", "wrong-password"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("이메일 또는 비밀번호가 올바르지 않습니다.");
    }

    @Test
    void loginWithCorrectCredentialsReturnsAnAccessAndRefreshToken() {
        User user = new User("editor@test.com", REAL_ENCODER.encode("correct-password"), UserRole.EDITOR);
        when(userRepository.findByEmail("editor@test.com")).thenReturn(Optional.of(user));
        when(jwtTokenProvider.generateAccessToken(user)).thenReturn("jwt-value");
        when(jwtTokenProvider.getAccessTokenTtlSeconds()).thenReturn(3600L);
        when(tokenService.issueRefreshToken(user.getId())).thenReturn("refresh-value");

        AuthTokenResponse actual = authService.login("editor@test.com", "correct-password");

        assertThat(actual).isEqualTo(new AuthTokenResponse("jwt-value", "Bearer", 3600L, "refresh-value"));
    }

    @Test
    void refreshWithAValidTokenIssuesANewTokenPairAndConsumesTheOldOne() {
        User user = new User("editor@test.com", "hashed", UserRole.EDITOR);
        setId(user, 7L);
        when(tokenService.consumeRefreshToken("old-refresh")).thenReturn(Optional.of(7L));
        when(userRepository.findById(7L)).thenReturn(Optional.of(user));
        when(jwtTokenProvider.generateAccessToken(user)).thenReturn("new-jwt");
        when(jwtTokenProvider.getAccessTokenTtlSeconds()).thenReturn(3600L);
        when(tokenService.issueRefreshToken(7L)).thenReturn("new-refresh");

        AuthTokenResponse actual = authService.refresh("old-refresh");

        assertThat(actual).isEqualTo(new AuthTokenResponse("new-jwt", "Bearer", 3600L, "new-refresh"));
    }

    @Test
    void refreshWithAnUnknownOrExpiredTokenIsRejected() {
        when(tokenService.consumeRefreshToken("bad-token")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh("bad-token"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void refreshForAUserThatNoLongerExistsIsRejected() {
        when(tokenService.consumeRefreshToken("old-refresh")).thenReturn(Optional.of(99L));
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> authService.refresh("old-refresh"))
                .isInstanceOf(InvalidCredentialsException.class);
    }

    @Test
    void logoutBlacklistsTheAccessTokenAndRevokesTheRefreshToken() {
        Claims claims = mock(Claims.class);
        when(claims.getId()).thenReturn("jti-123");
        Date expiry = Date.from(Instant.now().plusSeconds(120));
        when(claims.getExpiration()).thenReturn(expiry);
        when(jwtTokenProvider.parseClaims("valid-access-token")).thenReturn(claims);

        authService.logout("valid-access-token", "some-refresh-token");

        verify(tokenService).blacklistAccessToken("jti-123", expiry.toInstant());
        verify(tokenService).revokeRefreshToken("some-refresh-token");
    }

    @Test
    void logoutWithoutARefreshTokenOnlyBlacklistsTheAccessToken() {
        Claims claims = mock(Claims.class);
        when(claims.getId()).thenReturn("jti-123");
        when(claims.getExpiration()).thenReturn(Date.from(Instant.now().plusSeconds(120)));
        when(jwtTokenProvider.parseClaims("valid-access-token")).thenReturn(claims);

        authService.logout("valid-access-token", null);

        verify(tokenService, never()).revokeRefreshToken(any());
    }

    @Test
    void logoutSwallowsAnAlreadyInvalidAccessTokenButStillRevokesTheRefreshToken() {
        when(jwtTokenProvider.parseClaims("garbage")).thenThrow(new JwtException("malformed"));

        authService.logout("garbage", "some-refresh-token");

        verify(tokenService, never()).blacklistAccessToken(any(), any());
        verify(tokenService).revokeRefreshToken("some-refresh-token");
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
