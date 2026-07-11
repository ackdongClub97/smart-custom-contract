package com.scp.platform.auth;

public record AuthTokenResponse(
        String accessToken,
        String tokenType,
        long expiresInSeconds,
        String refreshToken
) {
}
