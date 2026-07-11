package com.scp.platform.contract;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.when;

import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.template.Template;
import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionService;
import com.scp.platform.variable.Variable;
import com.scp.platform.variable.VariableRepository;
import com.scp.platform.variable.VariableType;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

/**
 * Covers why a contract can't silently render with a blank spot where required data was
 * supposed to go (see PLANNING.md 트러블슈팅) — a registered Variable with no defaultValue
 * must block the contract if missing, one with a defaultValue must transparently fill in.
 */
@ExtendWith(MockitoExtension.class)
class ContractLifecycleServiceTest {

    private static final Long TEMPLATE_VERSION_ID = 10L;

    @Mock
    private ContractRepository contractRepository;

    @Mock
    private TemplateVersionService templateVersionService;

    @Mock
    private VariableRepository variableRepository;

    private ContractLifecycleService service;

    @BeforeEach
    void setUp() {
        service = new ContractLifecycleService(contractRepository, templateVersionService, variableRepository);
    }

    private TemplateVersion draftVersion() {
        return new TemplateVersion(new Template("계약서", "재료비"), 1, "<p>{{price}}</p>", 1L);
    }

    /** Variable registration requires DRAFT (see Variable's constructor) — publish only after. */
    private void publish(TemplateVersion version) {
        version.requestReview(1L);
        version.approve(2L);
        version.publish();
    }

    @Test
    void rejectsWhenARequiredVariableWithNoDefaultIsMissing() {
        TemplateVersion version = draftVersion();
        Variable required = new Variable("price", VariableType.STRING, null, version);
        publish(version);
        when(templateVersionService.getVersion(TEMPLATE_VERSION_ID)).thenReturn(version);
        when(variableRepository.findByTemplateVersionId(TEMPLATE_VERSION_ID)).thenReturn(List.of(required));

        assertThatThrownBy(() -> service.prepareInput(TEMPLATE_VERSION_ID, Map.of()))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("price");
    }

    @Test
    void fillsInDefaultValueWhenVariableIsMissingFromData() {
        TemplateVersion version = draftVersion();
        Variable withDefault = new Variable("companyName", VariableType.STRING, "삼성전자", version);
        publish(version);
        when(templateVersionService.getVersion(TEMPLATE_VERSION_ID)).thenReturn(version);
        when(variableRepository.findByTemplateVersionId(TEMPLATE_VERSION_ID)).thenReturn(List.of(withDefault));

        ContractLifecycleService.EffectiveContractInput result = service.prepareInput(TEMPLATE_VERSION_ID, Map.of());

        assertThat(result.effectiveData()).containsEntry("companyName", "삼성전자");
    }

    @Test
    void providedValueOverridesTheRegisteredDefault() {
        TemplateVersion version = draftVersion();
        Variable withDefault = new Variable("companyName", VariableType.STRING, "삼성전자", version);
        publish(version);
        when(templateVersionService.getVersion(TEMPLATE_VERSION_ID)).thenReturn(version);
        when(variableRepository.findByTemplateVersionId(TEMPLATE_VERSION_ID)).thenReturn(List.of(withDefault));

        ContractLifecycleService.EffectiveContractInput result =
                service.prepareInput(TEMPLATE_VERSION_ID, Map.of("companyName", "LG전자"));

        assertThat(result.effectiveData()).containsEntry("companyName", "LG전자");
    }

    @Test
    void noRegisteredVariablesMeansWhateverDataWasSentPassesThrough() {
        TemplateVersion version = draftVersion();
        publish(version);
        when(templateVersionService.getVersion(TEMPLATE_VERSION_ID)).thenReturn(version);
        when(variableRepository.findByTemplateVersionId(TEMPLATE_VERSION_ID)).thenReturn(List.of());

        ContractLifecycleService.EffectiveContractInput result =
                service.prepareInput(TEMPLATE_VERSION_ID, Map.of("anything", "x"));

        assertThat(result.effectiveData()).containsEntry("anything", "x");
    }

    @Test
    void rejectsWhenTemplateVersionIsNotPublished() {
        TemplateVersion draft = draftVersion();
        when(templateVersionService.getVersion(TEMPLATE_VERSION_ID)).thenReturn(draft);

        assertThatThrownBy(() -> service.prepareInput(TEMPLATE_VERSION_ID, Map.of()))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void createInitialStartsTheContractAsGenerating() {
        TemplateVersion version = draftVersion();
        publish(version);
        when(templateVersionService.getVersion(TEMPLATE_VERSION_ID)).thenReturn(version);
        when(variableRepository.findByTemplateVersionId(TEMPLATE_VERSION_ID)).thenReturn(List.of());
        when(contractRepository.save(org.mockito.ArgumentMatchers.any(Contract.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        ContractLifecycleService.PendingContract pending =
                service.createInitial(TEMPLATE_VERSION_ID, 1L, 99L, Map.of("price", "1000"));

        assertThat(pending.contract().getStatus()).isEqualTo(ContractStatus.GENERATING);
        assertThat(pending.contract().getCounterpartyId()).isEqualTo(99L);
        assertThat(pending.effectiveData()).containsEntry("price", "1000");
    }

    @Test
    void createInitialRejectsSelfAsCounterparty() {
        TemplateVersion version = draftVersion();
        publish(version);
        when(templateVersionService.getVersion(TEMPLATE_VERSION_ID)).thenReturn(version);
        when(variableRepository.findByTemplateVersionId(TEMPLATE_VERSION_ID)).thenReturn(List.of());

        assertThatThrownBy(() -> service.createInitial(TEMPLATE_VERSION_ID, 1L, 1L, Map.of("price", "1000")))
                .isInstanceOf(InvalidRequestException.class);
    }

    @Test
    void approveDelegatesToTheFoundContract() {
        TemplateVersion version = draftVersion();
        publish(version);
        Contract contract = new Contract(version, 1L, 99L);
        contract.markPending("s3/key.pdf");
        when(contractRepository.findById(5L)).thenReturn(Optional.of(contract));

        Contract result = service.approve(5L, 99L);

        assertThat(result.getStatus()).isEqualTo(ContractStatus.COMPLETED);
    }

    @Test
    void rejectDelegatesToTheFoundContract() {
        TemplateVersion version = draftVersion();
        publish(version);
        Contract contract = new Contract(version, 1L, 99L);
        contract.markPending("s3/key.pdf");
        when(contractRepository.findById(5L)).thenReturn(Optional.of(contract));

        Contract result = service.reject(5L, 99L, "조건 불일치");

        assertThat(result.getStatus()).isEqualTo(ContractStatus.FAILED);
        assertThat(result.getRejectionReason()).isEqualTo("조건 불일치");
    }
}
