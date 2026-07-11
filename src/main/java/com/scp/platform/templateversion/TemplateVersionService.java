package com.scp.platform.templateversion;

import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.pdf.PdfRenderService;
import com.scp.platform.template.Template;
import com.scp.platform.template.TemplateRepository;
import com.scp.platform.variable.Variable;
import com.scp.platform.variable.VariableRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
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
    private final VariableRepository variableRepository;
    private final PdfRenderService pdfRenderService;

    /**
     * validFrom/validTo are entered here — at creation — rather than at REVIEW/APPROVE,
     * since it's the author (EDITOR) who should decide the usage period, not the approver
     * rubber-stamping it later (PLANNING.md 9.3 "예약 발행"). This is always a brand-new
     * Template with no prior versions, so the overlap check trivially passes here — it's
     * kept for symmetry with branchNewDraft rather than special-cased away.
     */
    @Transactional
    public TemplateVersion createInitialVersion(
            Long templateId, String html, Long createdBy, LocalDate validFrom, LocalDate validTo) {
        Template template = getTemplate(templateId);
        checkNoOverlap(templateId, null, validFrom, validTo);
        TemplateVersion version = new TemplateVersion(template, 1, html, createdBy, validFrom, validTo);
        return templateVersionRepository.save(version);
    }

    /**
     * Editing a REVIEW/APPROVED/PUBLISHED version never mutates it in place; it branches
     * a new DRAFT version so the in-flight approval (or the live PUBLISHED version) is
     * left untouched. See PLANNING.md 9.3 "REVIEW 중 편집". validFrom/validTo are entered
     * here (by the EDITOR branching the new version), same reasoning as createInitialVersion.
     */
    @Transactional
    public TemplateVersion branchNewDraft(
            Long fromVersionId, String html, Long createdBy, LocalDate validFrom, LocalDate validTo) {
        TemplateVersion source = getVersion(fromVersionId);
        Long templateId = source.getTemplate().getId();
        checkNoOverlap(templateId, null, validFrom, validTo);
        int nextVersionNo = templateVersionRepository.findMaxVersionNo(templateId) + 1;
        TemplateVersion draft = new TemplateVersion(source.getTemplate(), nextVersionNo, html, createdBy, validFrom, validTo);
        return templateVersionRepository.save(draft);
    }

    /** Content and usage period are already fixed at creation — REVIEW is submission only. */
    @Transactional
    public TemplateVersion requestReview(Long versionId, Long requestedBy) {
        TemplateVersion version = getVersion(versionId);
        version.requestReview(requestedBy);
        return version;
    }

    /**
     * Corrects a version's usage period after REVIEW/APPROVE/PUBLISH — see
     * TemplateVersion#updateValidityPeriod for why this stays open past PUBLISHED.
     */
    @Transactional
    @CacheEvict(cacheNames = PUBLISHED_CACHE, key = "#versionId")
    public TemplateVersion updateValidityPeriod(Long versionId, LocalDate validFrom, LocalDate validTo) {
        TemplateVersion version = getVersion(versionId);
        checkNoOverlap(version.getTemplate().getId(), version.getId(), validFrom, validTo);
        version.updateValidityPeriod(validFrom, validTo);
        return version;
    }

    /**
     * Same-template-only scope (PLANNING.md 9.3 "예약 발행"): two different Templates can
     * share a category and freely have overlapping usage periods — only versions of the
     * SAME Template must not conflict, since only one of them can ever be "the" active
     * contract text for that Template at a given moment. excludeVersionId is null for a
     * not-yet-persisted version (create/branch time) — see the repository query.
     */
    private void checkNoOverlap(Long templateId, Long excludeVersionId, LocalDate validFrom, LocalDate validTo) {
        if (validFrom == null && validTo == null) {
            return;
        }
        List<TemplateVersion> siblings = templateVersionRepository.findActiveSiblingsExcluding(templateId, excludeVersionId);
        for (TemplateVersion sibling : siblings) {
            if (sibling.overlapsWith(validFrom, validTo)) {
                throw new InvalidRequestException(
                        "사용 기간이 v" + sibling.getVersionNo() + "(" + sibling.getStatus() + ")와 겹칩니다: "
                                + sibling.getValidFrom() + " ~ " + sibling.getValidTo());
            }
        }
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
     * a version's validFrom arrives — the scheduler calls this method (a different bean's
     * public method, going through the real Spring proxy) rather than duplicating this
     * logic, so both paths get the same single-ownership guarantee and cache eviction.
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

    /**
     * Lets an EDITOR/APPROVER see the rendered layout before a version is PUBLISHED (see
     * ContractLifecycleService#prepareInput, which refuses anything but PUBLISHED — there's
     * no real contract data yet at REVIEW time to satisfy that check). Every registered
     * Variable is filled in with its own name rather than left as a raw {{...}} placeholder
     * or requiring real values, since this is a structural/content check, not a simulation
     * of an actual filled-in contract.
     */
    public String previewRendering(Long versionId) {
        TemplateVersion version = getVersion(versionId);
        Map<String, Object> placeholderData = variableRepository.findByTemplateVersionId(versionId).stream()
                .collect(Collectors.toMap(Variable::getName, Variable::getName));
        return pdfRenderService.renderHtml(version.getHtml(), placeholderData);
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
