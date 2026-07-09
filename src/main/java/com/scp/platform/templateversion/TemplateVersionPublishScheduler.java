package com.scp.platform.templateversion;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Polls for APPROVED versions whose scheduledPublishAt has arrived and publishes them
 * (see PLANNING.md 9.3 "예약 발행"). Deliberately calls templateVersionService.publish(id)
 * — a different bean's public method, invoked through its real Spring proxy — rather than
 * duplicating the publish logic here, so scheduled and manual publishing both go through
 * the same PUBLISHED single-ownership guarantee and cache eviction (see that method).
 *
 * One version failing to publish (e.g. a stale optimistic-lock conflict) must not block
 * the rest of the batch, so each is published in its own try/catch.
 */
@Component
@RequiredArgsConstructor
public class TemplateVersionPublishScheduler {

    private static final Logger log = LoggerFactory.getLogger(TemplateVersionPublishScheduler.class);

    private final TemplateVersionRepository templateVersionRepository;
    private final TemplateVersionService templateVersionService;

    @Scheduled(fixedDelayString = "${scp.scheduled-publish.check-interval-ms:60000}")
    public void publishDueVersions() {
        List<TemplateVersion> due = templateVersionRepository.findDueForScheduledPublish(LocalDateTime.now());
        for (TemplateVersion version : due) {
            try {
                templateVersionService.publish(version.getId());
                log.info("예약 발행 완료: templateVersionId={}, scheduledPublishAt={}",
                        version.getId(), version.getScheduledPublishAt());
            } catch (RuntimeException e) {
                log.error("예약 발행 실패: templateVersionId={}", version.getId(), e);
            }
        }
    }
}
