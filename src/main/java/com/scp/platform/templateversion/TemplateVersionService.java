package com.scp.platform.templateversion;

import com.scp.platform.template.Template;
import com.scp.platform.template.TemplateRepository;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class TemplateVersionService {

    private static final String PUBLISHED_CACHE = "publishedTemplateVersions";

    private final TemplateRepository templateRepository;
    private final TemplateVersionRepository templateVersionRepository;

    @Transactional
    public TemplateVersion createInitialVersion(Long templateId, String html, Long createdBy) {
        Template template = getTemplate(templateId);
        TemplateVersion version = new TemplateVersion(template, 1, html, createdBy);
        return templateVersionRepository.save(version);
    }

    /**
     * Editing a REVIEW/APPROVED/PUBLISHED version never mutates it in place; it branches
     * a new DRAFT version so the in-flight approval (or the live PUBLISHED version) is
     * left untouched. See PLANNING.md 9.3 "REVIEW 중 편집".
     */
    @Transactional
    public TemplateVersion branchNewDraft(Long fromVersionId, String html, Long createdBy) {
        TemplateVersion source = getVersion(fromVersionId);
        int nextVersionNo = templateVersionRepository.findMaxVersionNo(source.getTemplate().getId()) + 1;
        TemplateVersion draft = new TemplateVersion(source.getTemplate(), nextVersionNo, html, createdBy);
        return templateVersionRepository.save(draft);
    }

    @Transactional
    public TemplateVersion requestReview(Long versionId, Long requestedBy, LocalDateTime scheduledPublishAt) {
        TemplateVersion version = getVersion(versionId);
        version.requestReview(requestedBy, scheduledPublishAt);
        return version;
    }

    @Transactional
    public TemplateVersion approve(Long versionId, Long approvedBy) {
        TemplateVersion version = getVersion(versionId);
        version.approve(approvedBy);
        return version;
    }

    @Transactional
    public TemplateVersion reject(Long versionId, Long rejectedBy, String reason) {
        TemplateVersion version = getVersion(versionId);
        version.reject(rejectedBy, reason);
        return version;
    }

    /**
     * Publishing enforces PUBLISHED single-ownership per template (PLANNING.md 9.3
     * "PUBLISHED 단일성"): any existing PUBLISHED version of the same template is
     * archived in the same transaction before the new one goes live.
     *
     * Called both for a manual PUBLISH action and by TemplateVersionPublishScheduler once
     * a version's scheduledPublishAt arrives — the scheduler calls this method (a
     * different bean's public method, going through the real Spring proxy) rather than
     * duplicating this logic, so both paths get the same single-ownership guarantee and
     * cache eviction.
     */
    @Transactional
    @CacheEvict(cacheNames = PUBLISHED_CACHE, key = "#versionId")
    public TemplateVersion publish(Long versionId) {
        TemplateVersion version = getVersion(versionId);
        templateVersionRepository.findByTemplateIdAndStatus(version.getTemplate().getId(), TemplateVersionStatus.PUBLISHED)
                .ifPresent(TemplateVersion::archive);
        version.publish();
        return version;
    }

    @Transactional
    @CacheEvict(cacheNames = PUBLISHED_CACHE, key = "#versionId")
    public TemplateVersion archive(Long versionId) {
        TemplateVersion version = getVersion(versionId);
        version.archive();
        return version;
    }

    @Cacheable(cacheNames = PUBLISHED_CACHE, key = "#templateId")
    public TemplateVersion getPublishedVersion(Long templateId) {
        return templateVersionRepository.findByTemplateIdAndStatus(templateId, TemplateVersionStatus.PUBLISHED)
                .orElseThrow(() -> new IllegalArgumentException("PUBLISHED 버전이 없습니다. templateId=" + templateId));
    }

    public List<TemplateVersion> listVersions(Long templateId) {
        return templateVersionRepository.findByTemplateIdOrderByVersionNoDesc(templateId);
    }

    public List<TemplateVersion> listAllPublished() {
        return templateVersionRepository.findAllPublished();
    }

    public TemplateVersion getVersion(Long versionId) {
        return templateVersionRepository.findById(versionId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 템플릿 버전입니다. id=" + versionId));
    }

    private Template getTemplate(Long templateId) {
        return templateRepository.findById(templateId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 템플릿입니다. id=" + templateId));
    }
}
