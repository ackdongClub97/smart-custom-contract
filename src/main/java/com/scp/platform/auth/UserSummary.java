package com.scp.platform.auth;

/** Returned from the API instead of the User entity so passwordHash never leaks. */
public record UserSummary(Long id, String email, UserRole role) {

    public static UserSummary of(User user) {
        return new UserSummary(user.getId(), user.getEmail(), user.getRole());
    }
}
