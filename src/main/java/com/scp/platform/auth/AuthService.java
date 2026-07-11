package com.scp.platform.auth;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtTokenProvider jwtTokenProvider;
    private final TokenService tokenService;

    @Transactional
    public User register(String email, String rawPassword, UserRole role) {
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException("이미 가입된 이메일입니다: " + email);
        }
        User user = new User(email, passwordEncoder.encode(rawPassword), role);
        return userRepository.save(user);
    }

    public AuthTokenResponse login(String email, String rawPassword) {
        User user = userRepository.findByEmail(email)
                .orElseThrow(() -> new InvalidCredentialsException("이메일 또는 비밀번호가 올바르지 않습니다."));
        if (!passwordEncoder.matches(rawPassword, user.getPasswordHash())) {
            throw new InvalidCredentialsException("이메일 또는 비밀번호가 올바르지 않습니다.");
        }
        return issueTokens(user);
    }

    /** The refresh token is single-use (see TokenService) — this call also invalidates it. */
    public AuthTokenResponse refresh(String refreshToken) {
        Long userId = tokenService.consumeRefreshToken(refreshToken)
                .orElseThrow(() -> new InvalidCredentialsException("유효하지 않거나 만료된 리프레시 토큰입니다."));
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new InvalidCredentialsException("존재하지 않는 사용자입니다."));
        return issueTokens(user);
    }

    /**
     * Blacklists the access token by jti (see TokenService) and, if provided, revokes the
     * refresh token too. An already-expired/malformed access token has nothing worth
     * blacklisting, so that failure is swallowed rather than surfaced — the caller's goal
     * ("stop this session") is already satisfied either way.
     */
    public void logout(String accessToken, String refreshToken) {
        try {
            Claims claims = jwtTokenProvider.parseClaims(accessToken);
            tokenService.blacklistAccessToken(claims.getId(), claims.getExpiration().toInstant());
        } catch (JwtException | IllegalArgumentException e) {
            // already invalid/expired — nothing to blacklist
        }
        if (refreshToken != null && !refreshToken.isBlank()) {
            tokenService.revokeRefreshToken(refreshToken);
        }
    }

    private AuthTokenResponse issueTokens(User user) {
        String accessToken = jwtTokenProvider.generateAccessToken(user);
        String refreshToken = tokenService.issueRefreshToken(user.getId());
        return new AuthTokenResponse(accessToken, "Bearer", jwtTokenProvider.getAccessTokenTtlSeconds(), refreshToken);
    }
}
