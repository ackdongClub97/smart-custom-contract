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
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.Set;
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

    // @Lob alone let Hibernate/MySQL Connector-J pick TINYTEXT (255-byte limit) here in
    // practice — fine for the hand-typed HTML used until now, but nowhere near enough for
    // docx4j's verbose Word-to-HTML output. LONGTEXT is the safe upper bound.
    @Lob
    @Column(nullable = false, columnDefinition = "LONGTEXT")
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
     * Both optional, both dates (no time-of-day — a contract's usage period is a calendar
     * concept, entered/displayed as yyyyMMdd, e.g. 20260801) — the period this version is
     * meant to be in force for, with validTo INCLUSIVE (the version is still valid through
     * the end of that calendar day). Set at construction time (POST/PUT — see
     * TemplateVersionService), i.e. by whoever is actually authoring the content, not by
     * the approver at REVIEW/APPROVE. Unlike html, these two fields stay editable through
     * APPROVED and PUBLISHED (see updateValidityPeriod) since schedules legitimately shift
     * after the fact. A null bound means "open-ended" on that side. Once validFrom arrives,
     * TemplateVersionPublishScheduler auto-publishes (see PLANNING.md 9.3 "예약 발행").
     * Manual PUBLISH still works regardless of whether these are set, e.g. to release early.
     */
    private LocalDate validFrom;
    private LocalDate validTo;

    @Version
    private Long lockVersion;

    /** Editing the usage period no longer makes sense once a version is dead history. */
    private static final Set<TemplateVersionStatus> VALIDITY_PERIOD_EDITABLE_STATUSES =
            EnumSet.of(TemplateVersionStatus.DRAFT, TemplateVersionStatus.REVIEW,
                    TemplateVersionStatus.APPROVED, TemplateVersionStatus.PUBLISHED);

    public TemplateVersion(Template template, Integer versionNo, String html, Long createdBy) {
        this(template, versionNo, html, createdBy, null, null);
    }

    /**
     * validFrom/validTo are optional — null on both means "wait for a manual PUBLISH
     * action later, no defined usage period". Validated here (future start, start before
     * end) since this is where they're first set; the overlap-with-other-versions check
     * (PLANNING.md 9.3 "예약 발행") lives in TemplateVersionService instead, since it needs
     * to query sibling versions this entity has no access to.
     */
    public TemplateVersion(Template template, Integer versionNo, String html, Long createdBy,
                           LocalDate validFrom, LocalDate validTo) {
        validateRange(validFrom, validTo);
        if (validFrom != null && validFrom.isBefore(LocalDate.now())) {
            throw new InvalidRequestException("사용 시작일은 오늘 이후여야 합니다.");
        }
        this.template = template;
        this.versionNo = versionNo;
        this.html = html;
        this.status = TemplateVersionStatus.DRAFT;
        this.createdBy = createdBy;
        this.createdAt = LocalDateTime.now();
        this.validFrom = validFrom;
        this.validTo = validTo;
    }

    public void updateContent(String html) {
        if (status.isContentLocked() || status != TemplateVersionStatus.DRAFT) {
            throw new ImmutableVersionException(
                    "DRAFT 상태의 버전만 내용을 수정할 수 있습니다. 현재 상태: " + status);
        }
        this.html = html;
    }

    /** Content and usage period are already set (at construction) by the time this is called. */
    public void requestReview(Long requestedBy) {
        transitionTo(TemplateVersionStatus.REVIEW);
        this.reviewRequestedBy = requestedBy;
        this.reviewRequestedAt = LocalDateTime.now();
    }

    /**
     * Corrects the usage period after the fact — deliberately allowed through APPROVED and
     * PUBLISHED (unlike html, which locks at PUBLISHED) since real-world schedules shift.
     * Unlike the constructor, validFrom is not required to be in the future here: fixing an
     * already-published version's dates retroactively is a legitimate use case. The
     * overlap check again lives in the service layer.
     */
    public void updateValidityPeriod(LocalDate validFrom, LocalDate validTo) {
        if (!VALIDITY_PERIOD_EDITABLE_STATUSES.contains(status)) {
            throw new ImmutableVersionException(
                    "이 상태의 버전은 사용 기간을 수정할 수 없습니다. 현재 상태: " + status);
        }
        validateRange(validFrom, validTo);
        this.validFrom = validFrom;
        this.validTo = validTo;
    }

    private void validateRange(LocalDate validFrom, LocalDate validTo) {
        if (validFrom != null && validTo != null && validFrom.isAfter(validTo)) {
            throw new InvalidRequestException("사용 시작일은 종료일보다 이전이거나 같아야 합니다.");
        }
    }

    /** null on either side is treated as unbounded (open start / open end). validTo is inclusive. */
    public boolean overlapsWith(LocalDate otherFrom, LocalDate otherTo) {
        return rangesOverlap(this.validFrom, this.validTo, otherFrom, otherTo);
    }

    /** Both ends inclusive — two ranges overlap iff aStart <= bEnd && bStart <= aEnd. */
    static boolean rangesOverlap(LocalDate aFrom, LocalDate aTo, LocalDate bFrom, LocalDate bTo) {
        LocalDate aStart = aFrom != null ? aFrom : LocalDate.MIN;
        LocalDate aEnd = aTo != null ? aTo : LocalDate.MAX;
        LocalDate bStart = bFrom != null ? bFrom : LocalDate.MIN;
        LocalDate bEnd = bTo != null ? bTo : LocalDate.MAX;
        return !aStart.isAfter(bEnd) && !bStart.isAfter(aEnd);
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
