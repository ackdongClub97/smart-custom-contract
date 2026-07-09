package com.scp.platform.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
 * below, not just the general "login fails" case.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    private static final PasswordEncoder REAL_ENCODER = new BCryptPasswordEncoder();

    @Mock
    private UserRepository userRepository;

    @Mock
    private JwtTokenProvider jwtTokenProvider;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, REAL_ENCODER, jwtTokenProvider);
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
        when(userRepository.findByEmail("nobody@test.com")).thenReturn(java.util.Optional.empty());

        assertThatThrownBy(() -> authService.login("nobody@test.com", "whatever"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("이메일 또는 비밀번호가 올바르지 않습니다.");
    }

    @Test
    void loginWithWrongPasswordFailsWithTheSameGenericMessageAsUnknownEmail() {
        User user = new User("editor@test.com", REAL_ENCODER.encode("correct-password"), UserRole.EDITOR);
        when(userRepository.findByEmail("editor@test.com")).thenReturn(java.util.Optional.of(user));

        assertThatThrownBy(() -> authService.login("editor@test.com", "wrong-password"))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("이메일 또는 비밀번호가 올바르지 않습니다.");
    }

    @Test
    void loginWithCorrectCredentialsReturnsTheIssuedToken() {
        User user = new User("editor@test.com", REAL_ENCODER.encode("correct-password"), UserRole.EDITOR);
        AuthTokenResponse expectedToken = new AuthTokenResponse("jwt-value", "Bearer", 3600);
        when(userRepository.findByEmail("editor@test.com")).thenReturn(java.util.Optional.of(user));
        when(jwtTokenProvider.generateToken(user)).thenReturn(expectedToken);

        AuthTokenResponse actual = authService.login("editor@test.com", "correct-password");

        assertThat(actual).isEqualTo(expectedToken);
    }
}
