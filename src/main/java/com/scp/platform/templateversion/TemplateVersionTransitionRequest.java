package com.scp.platform.templateversion;

import jakarta.validation.constraints.NotNull;

/**
 * The actor is always the authenticated principal (see TemplateVersionController), never
 * a client-supplied id — otherwise the self-approval check in TemplateVersion#approve
 * could be bypassed just by lying about who's making the request.
 * reason is only required when action is REJECT (validated in TemplateVersion#reject).
 * REVIEW carries no usage-period fields — validFrom/validTo are set at content-creation
 * time (POST /api/templates or PUT /api/templates/{id}) by the author, not here, and
 * corrected afterward via PATCH .../validity-period rather than by resubmitting REVIEW.
 */
public record TemplateVersionTransitionRequest(
        @NotNull TransitionAction action,
        String reason
) {
    public enum TransitionAction {
        REVIEW, APPROVE, REJECT, PUBLISH, ARCHIVE
    }
}
