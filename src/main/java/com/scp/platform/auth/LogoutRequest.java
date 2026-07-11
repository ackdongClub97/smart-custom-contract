package com.scp.platform.auth;

/**
 * refreshToken is optional (unlike RefreshTokenRequest) — a client that lost track of its
 * refresh token can still log out and have the access token blacklisted; the refresh token
 * will simply keep working until it naturally expires.
 */
public record LogoutRequest(
        String refreshToken
) {
}
