package com.scp.platform.templateversion;

import jakarta.validation.constraints.NotNull;
import java.time.LocalDateTime;

/**
 * The actor is always the authenticated principal (see TemplateVersionController), never
 * a client-supplied id — otherwise the self-approval check in TemplateVersion#approve
 * could be bypassed just by lying about who's making the request.
 * reason is only required when action is REJECT (validated in TemplateVersion#reject).
 * scheduledPublishAt is only meaningful when action is REVIEW, and even then optional —
 * null means "wait for a manual PUBLISH action" (see PLANNING.md 9.3 "예약 발행"). It's set
 * at REVIEW time rather than APPROVE so the approver reviews the content and the intended
 * publish date together, as one package.
 */
public record TemplateVersionTransitionRequest(
        @NotNull TransitionAction action,
        String reason,
        LocalDateTime scheduledPublishAt
) {
    public enum TransitionAction {
        REVIEW, APPROVE, REJECT, PUBLISH, ARCHIVE
    }
}
