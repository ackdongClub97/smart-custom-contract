package com.scp.platform.templateversion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.scp.platform.common.exception.IllegalStateTransitionException;
import com.scp.platform.common.exception.ImmutableVersionException;
import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.common.exception.SelfApprovalNotAllowedException;
import com.scp.platform.template.Template;
import java.time.LocalDateTime;
import org.junit.jupiter.api.Test;

/**
 * Covers the domain rules that exist specifically to keep a legal/contract document
 * trustworthy: nobody can rubber-stamp their own submission, a rejection can't be silent,
 * and published content can never be quietly edited after the fact.
 */
class TemplateVersionTest {

    private static final Long AUTHOR_ID = 1L;
    private static final Long APPROVER_ID = 2L;

    private TemplateVersion newDraft() {
        return new TemplateVersion(new Template("계약서"), 1, "<p>{{name}}</p>", AUTHOR_ID);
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
    void scheduledPublishAtGivenAtReviewTimeCarriesThroughApproval() {
        TemplateVersion version = newDraft();
        LocalDateTime scheduledPublishAt = LocalDateTime.now().plusDays(3);
        version.requestReview(AUTHOR_ID, scheduledPublishAt);

        assertThat(version.getScheduledPublishAt()).isEqualTo(scheduledPublishAt);

        // approve() takes no date argument — the value set at REVIEW time must survive
        // untouched, since re-specifying it at APPROVE would defeat the point of reviewing
        // content and publish date as one package.
        version.approve(APPROVER_ID);
        assertThat(version.getScheduledPublishAt()).isEqualTo(scheduledPublishAt);
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.APPROVED);
    }

    @Test
    void requestingReviewWithAPastScheduledPublishDateIsRejected() {
        TemplateVersion version = newDraft();
        LocalDateTime past = LocalDateTime.now().minusMinutes(1);

        assertThatThrownBy(() -> version.requestReview(AUTHOR_ID, past))
                .isInstanceOf(InvalidRequestException.class);
        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.DRAFT);
    }

    @Test
    void requestingReviewWithoutAScheduledDateLeavesItNull() {
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID);

        assertThat(version.getScheduledPublishAt()).isNull();
    }

    @Test
    void manualPublishStillWorksWhenNoScheduleWasSet() {
        TemplateVersion version = approvedVersion();
        assertThat(version.getScheduledPublishAt()).isNull();

        version.publish();

        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
    }

    @Test
    void manualPublishStillWorksEvenWithAFutureScheduleSet() {
        // An approver must always be able to release early — the schedule is a floor
        // ("no earlier than"), not a lock.
        TemplateVersion version = newDraft();
        version.requestReview(AUTHOR_ID, LocalDateTime.now().plusDays(3));
        version.approve(APPROVER_ID);

        version.publish();

        assertThat(version.getStatus()).isEqualTo(TemplateVersionStatus.PUBLISHED);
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
