package com.scp.platform.templateversion;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface TemplateVersionRepository extends JpaRepository<TemplateVersion, Long> {

    List<TemplateVersion> findByTemplateIdOrderByVersionNoDesc(Long templateId);

    Optional<TemplateVersion> findFirstByTemplateIdOrderByVersionNoDesc(Long templateId);

    Optional<TemplateVersion> findByTemplateIdAndStatus(Long templateId, TemplateVersionStatus status);

    @Query("select v from TemplateVersion v where v.status = 'PUBLISHED'")
    List<TemplateVersion> findAllPublished();

    @Query("select coalesce(max(v.versionNo), 0) from TemplateVersion v where v.template.id = :templateId")
    Integer findMaxVersionNo(@Param("templateId") Long templateId);

    @Query("select v from TemplateVersion v where v.status = 'APPROVED' "
            + "and v.validFrom is not null and v.validFrom <= :now")
    List<TemplateVersion> findDueForScheduledPublish(@Param("now") LocalDate now);

    /**
     * Candidates for the usage-period overlap check (PLANNING.md 9.3 "예약 발행"): only
     * APPROVED/PUBLISHED versions of the SAME template are "committed" enough to conflict
     * with — DRAFT/REVIEW haven't been approved yet, REJECTED/ARCHIVED are dead history.
     * excludeVersionId is nullable: a brand-new version being constructed at POST/PUT time
     * has no id yet, so there's nothing to exclude — every existing sibling is a candidate.
     */
    @Query("select v from TemplateVersion v where v.template.id = :templateId "
            + "and v.status in ('APPROVED', 'PUBLISHED') "
            + "and (:excludeVersionId is null or v.id <> :excludeVersionId)")
    List<TemplateVersion> findActiveSiblingsExcluding(
            @Param("templateId") Long templateId, @Param("excludeVersionId") Long excludeVersionId);
}
