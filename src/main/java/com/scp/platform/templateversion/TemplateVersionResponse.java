package com.scp.platform.templateversion;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * template is flattened to templateId instead of nesting the Template association.
 * TemplateVersion.template is @ManyToOne(fetch = LAZY); any TemplateVersion loaded via
 * findById (as opposed to freshly constructed) carries an uninitialized Hibernate proxy
 * for it, and with open-in-view: false the session is already closed by the time Jackson
 * would try to serialize the full nested Template — throwing LazyInitializationException.
 * Reading just the id off the proxy is safe (Hibernate populates it without a DB hit).
 */
public record TemplateVersionResponse(
        Long id,
        Long templateId,
        Integer versionNo,
        String html,
        TemplateVersionStatus status,
        Long createdBy,
        LocalDateTime createdAt,
        Long reviewRequestedBy,
        LocalDateTime reviewRequestedAt,
        Long approvedBy,
        LocalDateTime approvedAt,
        Long rejectedBy,
        LocalDateTime rejectedAt,
        String rejectionReason,
        LocalDateTime publishedAt,
        @JsonFormat(pattern = "yyyyMMdd") LocalDate validFrom,
        @JsonFormat(pattern = "yyyyMMdd") LocalDate validTo,
        Long lockVersion
) {
    public static TemplateVersionResponse of(TemplateVersion v) {
        return new TemplateVersionResponse(
                v.getId(),
                v.getTemplate().getId(),
                v.getVersionNo(),
                v.getHtml(),
                v.getStatus(),
                v.getCreatedBy(),
                v.getCreatedAt(),
                v.getReviewRequestedBy(),
                v.getReviewRequestedAt(),
                v.getApprovedBy(),
                v.getApprovedAt(),
                v.getRejectedBy(),
                v.getRejectedAt(),
                v.getRejectionReason(),
                v.getPublishedAt(),
                v.getValidFrom(),
                v.getValidTo(),
                v.getLockVersion()
        );
    }
}
