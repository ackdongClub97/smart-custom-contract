package com.scp.platform.templateversion;

import com.scp.platform.common.exception.IllegalStateTransitionException;
import com.scp.platform.common.exception.ImmutableVersionException;
import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.common.exception.SelfApprovalNotAllowedException;
import com.scp.platform.template.Template;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Lob;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;
import lombok.Getter;
import lombok.NoArgsConstructor;

/**
 * Content (html) is only ever mutable while status is DRAFT. Once REVIEW starts the
 * version is frozen for approval; editing it means branching a new DRAFT version instead
 * (see PLANNING.md 9.3 "REVIEW 중 편집").
 */
@Getter
@Entity
@Table(name = "template_version")
@NoArgsConstructor
public class TemplateVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "template_id", nullable = false)
    private Template template;

    @Column(nullable = false)
    private Integer versionNo;

    @Lob
    @Column(nullable = false)
    private String html;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private TemplateVersionStatus status;

    @Column(nullable = false, updatable = false)
    private Long createdBy;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    private Long reviewRequestedBy;
    private LocalDateTime reviewRequestedAt;

    private Long approvedBy;
    private LocalDateTime approvedAt;

    private Long rejectedBy;
    private LocalDateTime rejectedAt;
    private String rejectionReason;

    private LocalDateTime publishedAt;

    /**
     * Optional — set when REVIEW is requested, so an approver reviews the content and the
     * intended publish date together. Carries unchanged through APPROVED; once it arrives,
     * TemplateVersionPublishScheduler auto-publishes (see PLANNING.md 9.3 "예약 발행").
     * Manual PUBLISH still works regardless of whether this is set, e.g. to release early.
     */
    private LocalDateTime scheduledPublishAt;

    @Version
    private Long lockVersion;

    public TemplateVersion(Template template, Integer versionNo, String html, Long createdBy) {
        this.template = template;
        this.versionNo = versionNo;
        this.html = html;
        this.status = TemplateVersionStatus.DRAFT;
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
    }

    public void updateContent(String html) {
        if (status.isContentLocked() || status != TemplateVersionStatus.DRAFT) {
            throw new ImmutableVersionException(
                    "DRAFT 상태의 버전만 내용을 수정할 수 있습니다. 현재 상태: " + status);
        }
        this.html = html;
    }

    public void requestReview(Long requestedBy) {
        requestReview(requestedBy, null);
    }

    /**
     * scheduledPublishAt is optional — null means "wait for a manual PUBLISH action later".
     * Set here (not at APPROVE) so the approver reviews the content and the intended
     * publish date as one package, and approving doesn't require re-specifying it.
     */
    public void requestReview(Long requestedBy, LocalDateTime scheduledPublishAt) {
        if (scheduledPublishAt != null && scheduledPublishAt.isBefore(LocalDateTime.now())) {
            throw new InvalidRequestException("사용 가능 예정일은 현재 시각 이후여야 합니다.");
        }
        transitionTo(TemplateVersionStatus.REVIEW);
        this.reviewRequestedBy = requestedBy;
        this.reviewRequestedAt = LocalDateTime.now();
        this.scheduledPublishAt = scheduledPublishAt;
    }

    public void approve(Long approvedBy) {
        if (approvedBy.equals(this.createdBy) || approvedBy.equals(this.reviewRequestedBy)) {
            throw new SelfApprovalNotAllowedException("작성자 또는 검토 요청자는 스스로 승인할 수 없습니다.");
        }
        transitionTo(TemplateVersionStatus.APPROVED);
        this.approvedBy = approvedBy;
        this.approvedAt = LocalDateTime.now();
    }

    /** Rejecting always requires a reason — see PLANNING.md 9.3 "반려 흐름". */
    public void reject(Long rejectedBy, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new InvalidRequestException("반려 사유는 필수입니다.");
        }
        transitionTo(TemplateVersionStatus.REJECTED);
        this.rejectedBy = rejectedBy;
        this.rejectedAt = LocalDateTime.now();
        this.rejectionReason = reason;
    }

    public void publish() {
        transitionTo(TemplateVersionStatus.PUBLISHED);
        this.publishedAt = LocalDateTime.now();
    }

    public void archive() {
        transitionTo(TemplateVersionStatus.ARCHIVED);
    }

    private void transitionTo(TemplateVersionStatus next) {
        if (!status.canTransitionTo(next)) {
            throw new IllegalStateTransitionException(
                    "허용되지 않은 상태 전이입니다: " + status + " -> " + next);
        }
        this.status = next;
    }
}
