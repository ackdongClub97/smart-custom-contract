package com.scp.platform.variable;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record VariableRegisterRequest(
        @NotBlank String name,
        @NotNull VariableType type,
        String defaultValue
) {
}
