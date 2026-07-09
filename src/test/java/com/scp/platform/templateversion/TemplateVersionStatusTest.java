package com.scp.platform.templateversion;

import static com.scp.platform.templateversion.TemplateVersionStatus.APPROVED;
import static com.scp.platform.templateversion.TemplateVersionStatus.ARCHIVED;
import static com.scp.platform.templateversion.TemplateVersionStatus.DRAFT;
import static com.scp.platform.templateversion.TemplateVersionStatus.PUBLISHED;
import static com.scp.platform.templateversion.TemplateVersionStatus.REJECTED;
import static com.scp.platform.templateversion.TemplateVersionStatus.REVIEW;
import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;

/**
 * The state machine (PLANNING.md 9.1/9.2) is the core correctness guarantee of the whole
 * approval workflow — a gap here means a contract could get generated off a template that
 * was never actually approved. Verified exhaustively rather than by a few examples.
 */
class TemplateVersionStatusTest {

    @ParameterizedTest
    @EnumSource(TemplateVersionStatus.class)
    void onlyExplicitlyAllowedTransitionsSucceed(TemplateVersionStatus from) {
        Set<TemplateVersionStatus> allowed = switch (from) {
            case DRAFT -> Set.of(REVIEW);
            case REVIEW -> Set.of(APPROVED, REJECTED);
            case APPROVED -> Set.of(PUBLISHED);
            case REJECTED, ARCHIVED -> Set.of();
            case PUBLISHED -> Set.of(ARCHIVED);
        };

        for (TemplateVersionStatus to : EnumSet.allOf(TemplateVersionStatus.class)) {
            assertThat(from.canTransitionTo(to))
                    .as("%s -> %s", from, to)
                    .isEqualTo(allowed.contains(to));
        }
    }

    @ParameterizedTest
    @EnumSource(value = TemplateVersionStatus.class, names = {"PUBLISHED", "ARCHIVED"})
    void publishedAndArchivedLockContent(TemplateVersionStatus status) {
        assertThat(status.isContentLocked()).isTrue();
    }

    @ParameterizedTest
    @EnumSource(value = TemplateVersionStatus.class, names = {"DRAFT", "REVIEW", "APPROVED", "REJECTED"})
    void everyOtherStatusDoesNotLockContent(TemplateVersionStatus status) {
        assertThat(status.isContentLocked()).isFalse();
    }

    @Test
    void rejectedIsTerminalLikeArchived() {
        assertThat(REJECTED.canTransitionTo(APPROVED)).isFalse();
        assertThat(REJECTED.canTransitionTo(PUBLISHED)).isFalse();
        assertThat(REJECTED.canTransitionTo(DRAFT)).isFalse();
    }

    @Test
    void publishedCannotGoBackToDraft() {
        assertThat(PUBLISHED.canTransitionTo(DRAFT)).isFalse();
    }

    @Test
    void draftCannotSkipStraightToPublished() {
        assertThat(DRAFT.canTransitionTo(PUBLISHED)).isFalse();
    }
}
