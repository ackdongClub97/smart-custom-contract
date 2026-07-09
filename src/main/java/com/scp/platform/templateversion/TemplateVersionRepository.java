package com.scp.platform.templateversion;

import java.time.LocalDateTime;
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
            + "and v.scheduledPublishAt is not null and v.scheduledPublishAt <= :now")
    List<TemplateVersion> findDueForScheduledPublish(@Param("now") LocalDateTime now);
}
