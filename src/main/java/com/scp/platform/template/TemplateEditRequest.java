package com.scp.platform.template;

import jakarta.validation.constraints.NotBlank;

public record TemplateEditRequest(
        @NotBlank String html
) {
}
