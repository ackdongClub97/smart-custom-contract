package com.scp.platform.auth;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record RegisterRequest(
        @Email @NotNull String email,
        @Size(min = 8) String password,
        @NotNull UserRole role
) {
}
