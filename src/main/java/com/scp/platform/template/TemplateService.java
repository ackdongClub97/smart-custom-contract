package com.scp.platform.template;

import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TemplateService {

    private final TemplateRepository templateRepository;
    private final TemplateVersionService templateVersionService;

    @Transactional
    public TemplateVersion createTemplate(String title, String html, Long createdBy) {
        Template template = templateRepository.save(new Template(title));
        return templateVersionService.createInitialVersion(template.getId(), html, createdBy);
    }

    public List<TemplateSummary> listTemplates() {
        return templateRepository.findAll().stream()
                .map(template -> TemplateSummary.of(template,
                        templateVersionService.listVersions(template.getId()).get(0)))
                .toList();
    }

    public Template getTemplate(Long templateId) {
        return templateRepository.findById(templateId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 템플릿입니다. id=" + templateId));
    }

    /**
     * Always branches a new DRAFT version off the latest one (PLANNING.md 9.3
     * "REVIEW 중 편집") rather than mutating an in-flight REVIEW/PUBLISHED version.
     */
    @Transactional
    public TemplateVersion editTemplate(Long templateId, String html, Long editedBy) {
        TemplateVersion latest = templateVersionService.listVersions(templateId).get(0);
        return templateVersionService.branchNewDraft(latest.getId(), html, editedBy);
    }
}
