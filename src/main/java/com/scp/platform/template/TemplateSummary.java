package com.scp.platform.template;

import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionStatus;

/**
 * Template has no status column of its own; this projects the "current" status from
 * the latest TemplateVersion so it can never drift out of sync with the versions
 * (see PLANNING.md 8 "ERD 설계 포인트").
 */
public record TemplateSummary(
        Long id,
        String title,
        String category,
        Integer latestVersionNo,
        TemplateVersionStatus latestVersionStatus
) {
    public static TemplateSummary of(Template template, TemplateVersion latestVersion) {
        return new TemplateSummary(
                template.getId(),
                template.getTitle(),
                template.getCategory(),
                latestVersion.getVersionNo(),
                latestVersion.getStatus()
        );
    }
}
