package com.scp.platform.templateversion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scp.platform.common.exception.IllegalStateTransitionException;
import com.scp.platform.common.exception.ImmutableVersionException;
import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.common.exception.SelfApprovalNotAllowedException;
import com.scp.platform.template.Template;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/**
 * Covers the domain rules that exist specifically to keep a legal/contract document
 * trustworthy: nobody can rubber-stamp their own submission, a rejection can't be silent,
 * published content can never be quietly edited after the fact, and two versions of the
 * same template can't both claim to be "in force" over the same dates.
 */
class TemplateVersionTest {

    private static final Long AUTHOR_ID = 1L;
    private static final Long APPROVER_ID = 2L;

    private TemplateVersion newDraft() {
        return new TemplateVersion(new Template("계약서", "재료비"), 1, "<p>{{name}}</p>", AUTHOR_ID);
    }

    private TemplateVersion newDraft(LocalDate validFrom, LocalDate validTo) {
        return new TemplateVersion(new Template("계약서", "재료비"), 1, "<p>{{name}}</p>", AUTHOR_ID, validFrom, validTo);
    }

    @Test
    void draftCanBeEditedFreely() {
        TemplateVersion version = newDraft();
        version.updateContent("<p>변경됨</p>");
        assertThat(version.getHtml()).isEqualTo("<p>변경됨</p>");
    }

    @Test
    void editingIsRejectedOnceReviewHasStarted() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);

        assertThatThrownBy(() -> version.updateContent("<p>몰래 수정</p>"))
                .isInstanceOf(ImmutableVersionException.class);
        assertThat(version.getHtml()).isEqualTo("<p>{{name}}</p>");
    }

    @Test
    void editingIsRejectedAfterPublish() {
        TemplateVersion version = approvedVersion();
        version.publish();

        assertThatThrownBy(() -> version.updateContent("<p>발행 후 수정 시도</p>"))
                .isInstanceOf(ImmutableVersionException.class);
    }

    @Test
    void requestReviewRecordsWhoAndWhen() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);

        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.REVIEW);
        assertThat(version.getReviewRequestedBy()).isEqualTo(AUTHOR_ID);
        assertThat(version.getReviewRequestedAt()).isNotNull();
    }

    @Test
    void authorCannotApproveTheirOwnSubmission() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);

        assertThatThrownBy(() -> version.approve(AUTHOR_ID))
                .isInstanceOf(SelfApprovalNotAllowedException.class);
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.REVIEW);
    }

    @Test
    void reviewRequesterCannotApproveEvenIfNotTheOriginalAuthor() {
        // Guards against branching a new DRAFT under someone else's authorship and then
        // having the same person who requested review rubber-stamp it themselves.
        TemplateVersion version = newDraft();
        version.requestReview(APPROVER_ID);

        assertThatThrownBy(() -> version.approve(APPROVER_ID))
                .isInstanceOf(SelfApprovalNotAllowedException.class);
    }

    @Test
    void differentApproverCanApprove() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);
        version.approve(APPROVER_ID);

        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.APPROVED);
        assertThat(version.getApprovedBy()).isEqualTo(APPROVER_ID);
        assertThat(version.getApprovedAt()).isNotNull();
    }

    @Test
    void rejectingWithoutAReasonIsRejected() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);

        assertThatThrownBy(() -> version.reject(APPROVER_ID, null))
                .isInstanceOf(InvalidRequestException.class);
        assertThatThrownBy(() -> version.reject(APPROVER_ID, "   "))
                .isInstanceOf(InvalidRequestException.class);
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.REVIEW);
    }

    @Test
    void rejectingWithAReasonRecordsIt() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);
        version.reject(APPROVER_ID, "문구 수정 필요");

        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.REJECTED);
        assertThat(version.getRejectedBy()).isEqualTo(APPROVER_ID);
        assertThat(version.getRejectionReason()).isEqualTo("문구 수정 필요");
    }

    @Test
    void validityPeriodGivenAtCreationTimeCarriesThroughReviewAndApproval() {
        LocalDate from = LocalDate.now().plusDays(3);
        LocalDate to = LocalDate.now().plusDays(30);
        TemplateVersion version = newDraft(from, to);

        assertThat(version.getValidFrom()).isEqualTo(from);
        assertThat(version.getValidTo()).isEqualTo(to);

        // Neither requestReview() nor approve() takes date arguments — the values set at
        // construction (POST/PUT) time must survive untouched, since re-specifying them
        // at REVIEW/APPROVE would defeat the point of the author (not the approver)
        // deciding content and usage period as one package.
        version.requestReview(AUTHOR_ID);
        version.approve(APPROVER_ID);
        assertThat(version.getValidFrom()).isEqualTo(from);
        assertThat(version.getValidTo()).isEqualTo(to);
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.APPROVED);
    }

    @Test
    void constructingWithAPastStartDateIsRejected() {
        LocalDate past = LocalDate.now().minusDays(1);

        assertThatThrownBy(() -> newDraft(past, null))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void constructingWithStartAfterEndIsRejected() {
        LocalDate from = LocalDate.now().plusDays(10);
        LocalDate to = LocalDate.now().plusDays(5);

        assertThatThrownBy(() -> newDraft(from, to))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void requestingReviewWithoutDatesLeavesThemNull() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);

        assertThat(version.getValidFrom()).isNull();
        assertThat(version.getValidTo()).isNull();
    }

    @Test
    void manualPublishStillWorksWhenNoScheduleWasSet() {
        TemplateVersion version = approvedVersion();
        assertThat(version.getValidFrom()).isNull();

        version.publish();

        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
    }

    @Test
    void manualPublishStillWorksEvenWithAFutureScheduleSet() {
        // An approver must always be able to release early — the schedule is a floor
        // ("no earlier than"), not a lock.
        TemplateVersion version = newDraft(LocalDate.now().plusDays(3), null);
        version.requestReview(AUTHOR_ID);
        version.approve(APPROVER_ID);

        version.publish();

        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
    }

    @Test
    void validityPeriodCanBeCorrectedAfterApproval() {
        TemplateVersion version = newDraft(LocalDate.now().plusDays(3), null);
        version.requestReview(AUTHOR_ID);
        version.approve(APPROVER_ID);

        LocalDate corrected = LocalDate.now().plusDays(10);
        version.updateValidityPeriod(corrected, null);

        assertThat(version.getValidFrom()).isEqualTo(corrected);
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.APPROVED);
    }

    @Test
    void validityPeriodCanBeCorrectedAfterPublish() {
        TemplateVersion version = approvedVersion();
        version.publish();

        // Unlike requestReview, a past date is allowed here — retroactively fixing an
        // already-published version's dates is a legitimate use case.
        LocalDate past = LocalDate.now().minusDays(1);
        version.updateValidityPeriod(past, null);

        assertThat(version.getValidFrom()).isEqualTo(past);
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
    }

    @Test
    void validityPeriodCannotBeEditedOnAnArchivedVersion() {
        TemplateVersion version = approvedVersion();
        version.publish();
        version.archive();

        assertThatThrownBy(() -> version.updateValidityPeriod(LocalDate.now(), null))
                .isInstanceOf(ImmutableVersionException.class);
    }

    @Test
    void validityPeriodCannotBeEditedOnARejectedVersion() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);
        version.reject(APPROVER_ID, "반려 사유");

        assertThatThrownBy(() -> version.updateValidityPeriod(LocalDate.now(), null))
                .isInstanceOf(ImmutableVersionException.class);
    }

    @Test
    void updatingValidityPeriodStillEnforcesStartBeforeEnd() {
        TemplateVersion version = approvedVersion();
        LocalDate from = LocalDate.now().plusDays(10);
        LocalDate to = LocalDate.now().plusDays(5);

        assertThatThrownBy(() -> version.updateValidityPeriod(from, to))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void overlappingRangesAreDetected() {
        assertThat(TemplateVersion.rangesOverlap(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30),
                LocalDate.of(2026, 6, 1), LocalDate.of(2026, 12, 31)))
                .isTrue();
    }

    @Test
    void sameDayBoundaryCountsAsOverlapping() {
        // Both ends inclusive: v1 ending 6/30 and v2 starting 6/30 both claim that day.
        assertThat(TemplateVersion.rangesOverlap(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30),
                LocalDate.of(2026, 6, 30), LocalDate.of(2026, 12, 31)))
                .isTrue();
    }

    @Test
    void adjacentNonOverlappingRangesAreNotFlagged() {
        // v1 ends 6/30, v2 starts 7/1 — no shared day, back-to-back but not overlapping.
        assertThat(TemplateVersion.rangesOverlap(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 6, 30),
                LocalDate.of(2026, 7, 1), LocalDate.of(2026, 12, 31)))
                .isFalse();
    }

    @Test
    void openEndedRangeOverlapsAnythingAfterItsStart() {
        // validTo == null means "no defined end" — must still conflict with a later range.
        assertThat(TemplateVersion.rangesOverlap(
                LocalDate.of(2026, 1, 1), null,
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 6, 1)))
                .isTrue();
    }

    @Test
    void openStartedRangeOverlapsAnythingBeforeItsEnd() {
        assertThat(TemplateVersion.rangesOverlap(
                null, LocalDate.of(2026, 6, 30),
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1)))
                .isTrue();
    }

    @Test
    void fullyOpenRangesAlwaysOverlap() {
        assertThat(TemplateVersion.rangesOverlap(null, null, null, null)).isTrue();
    }

    @Test
    void clearlySeparateRangesDoNotOverlap() {
        assertThat(TemplateVersion.rangesOverlap(
                LocalDate.of(2026, 1, 1), LocalDate.of(2026, 3, 1),
                LocalDate.of(2027, 1, 1), LocalDate.of(2027, 3, 1)))
                .isFalse();
    }

    @Test
    void cannotApproveADraftThatWasNeverSubmittedForReview() {
        TemplateVersion version = newDraft();

        assertThatThrownBy(() -> version.approve(APPROVER_ID))
                .isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void cannotPublishWithoutApproval() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);

        assertThatThrownBy(version::publish)
                .isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void cannotArchiveBeforePublishing() {
        TemplateVersion version = approvedVersion();

        assertThatThrownBy(version::archive)
                .isInstanceOf(IllegalStateTransitionException.class);
    }

    @Test
    void fullHappyPathReachesArchived() {
        TemplateVersion version = approvedVersion();
        version.publish();
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
        assertThat(version.getPublishedAt()).isNotNull();

        version.archive();
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.ARCHIVED);
    }

    private TemplateVersion approvedVersion() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);
        version.approve(APPROVER_ID);
        return version;
    }
}
