package com.scp.platform.template;

import jakarta.validation.constraints.NotBlank;

public record TemplateCreateRequest(
        @NotBlank String title,
        @NotBlank String html
) {
}
