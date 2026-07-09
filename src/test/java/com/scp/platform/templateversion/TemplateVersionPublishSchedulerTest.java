package com.scp.platform.templateversion;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * A version failing to publish (e.g. a stale optimistic-lock conflict) must not stop the
 * rest of the batch from publishing — otherwise one bad row could silently freeze every
 * other scheduled release behind it. That resilience guarantee is the main risk here, not
 * the polling mechanism itself, so it's what's covered.
 */
@ExtendWith(MockitoExtension.class)
class TemplateVersionPublishSchedulerTest {

    @Mock
    private TemplateVersionRepository templateVersionRepository;

    @Mock
    private TemplateVersionService templateVersionService;

    @Test
    void publishesEveryDueVersion() {
        TemplateVersion first = mockVersion(1L);
        TemplateVersion second = mockVersion(2L);
        when(templateVersionRepository.findDueForScheduledPublish(any(LocalDateTime.class)))
                .thenReturn(List.of(first, second));

        new TemplateVersionPublishScheduler(templateVersionRepository, templateVersionService)
                .publishDueVersions();

        verify(templateVersionService).publish(1L);
        verify(templateVersionService).publish(2L);
    }

    @Test
    void oneVersionFailingToPublishDoesNotStopTheRest() {
        TemplateVersion first = mockVersion(1L);
        TemplateVersion second = mockVersion(2L);
        when(templateVersionRepository.findDueForScheduledPublish(any(LocalDateTime.class)))
                .thenReturn(List.of(first, second));
        when(templateVersionService.publish(1L))
                .thenThrow(new RuntimeException("optimistic lock conflict"));

        new TemplateVersionPublishScheduler(templateVersionRepository, templateVersionService)
                .publishDueVersions();

        verify(templateVersionService).publish(1L);
        verify(templateVersionService).publish(2L);
    }

    @Test
    void noDueVersionsMeansNoPublishCalls() {
        when(templateVersionRepository.findDueForScheduledPublish(any(LocalDateTime.class)))
                .thenReturn(List.of());

        new TemplateVersionPublishScheduler(templateVersionRepository, templateVersionService)
                .publishDueVersions();

        org.mockito.Mockito.verifyNoInteractions(templateVersionService);
    }

    private TemplateVersion mockVersion(Long id) {
        TemplateVersion version = org.mockito.Mockito.mock(TemplateVersion.class);
        when(version.getId()).thenReturn(id);
        return version;
    }
}
