package com.scp.platform.templateversion;

import java.util.Map;
import java.util.Set;

public enum TemplateVersionStatus {
    DRAFT,
    REVIEW,
    APPROVED,
    REJECTED,
    PUBLISHED,
    ARCHIVED;

    // Mirrors PLANNING.md section 9: DRAFT -> REVIEW -> APPROVED -> PUBLISHED -> ARCHIVED, forward only,
    // with REVIEW -> REJECTED as the reject branch. REJECTED is terminal, same as ARCHIVED:
    // fixing a rejected version means branching a new DRAFT, not transitioning it further.
    private static final Map<TemplateVersionStatus, Set<TemplateVersionStatus>> ALLOWED_TRANSITIONS = Map.of(
            DRAFT, Set.of(REVIEW),
            REVIEW, Set.of(APPROVED, REJECTED),
            APPROVED, Set.of(PUBLISHED),
            REJECTED, Set.of(),
            PUBLISHED, Set.of(ARCHIVED),
            ARCHIVED, Set.of()
    );

    public boolean canTransitionTo(TemplateVersionStatus next) {
        return ALLOWED_TRANSITIONS.getOrDefault(this, Set.of()).contains(next);
    }

    /** Once PUBLISHED, the version's content (html, variables) must never change again. */
    public boolean isContentLocked() {
        return this == PUBLISHED || this == ARCHIVED;
    }
}
