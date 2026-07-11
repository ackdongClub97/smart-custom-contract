package com.scp.platform.contract;

import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionService;
import com.scp.platform.templateversion.TemplateVersionStatus;
import com.scp.platform.variable.Variable;
import com.scp.platform.variable.VariableRepository;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Persistence boundary for a Contract's lifecycle, kept in its own bean rather than as
 * private methods on ContractService — @Transactional relies on a Spring AOP proxy, and a
 * self-invoked call (this.someMethod()) from within the same class bypasses that proxy
 * entirely, silently ignoring the annotation.
 *
 * ContractService.createContract's PDF render + S3 upload is slow external I/O that must
 * not run inside one long-lived DB transaction holding a connection open. Splitting
 * persistence into three short transactions here means a render/upload failure only rolls
 * back its own step — it can no longer undo the createInitial() row, and markGenerationFailed
 * uses REQUIRES_NEW so the GENERATION_FAILED record commits even though the caller is about
 * to propagate the exception (which would otherwise roll back whatever transaction is in
 * scope there).
 */
@Service
@RequiredArgsConstructor
class ContractLifecycleService {

    private final ContractRepository contractRepository;
    private final TemplateVersionService templateVersionService;
    private final VariableRepository variableRepository;

    record PendingContract(Contract contract, String templateHtml, Map<String, Object> effectiveData) {}

    record EffectiveContractInput(TemplateVersion templateVersion, Map<String, Object> effectiveData) {}

    @Transactional
    PendingContract createInitial(Long templateVersionId, Long memberId, Long counterpartyId, Map<String, Object> data) {
        EffectiveContractInput input = prepareInput(templateVersionId, data);
        Contract contract = contractRepository.save(
                new Contract(input.templateVersion(), memberId, counterpartyId));
        return new PendingContract(contract, input.templateVersion().getHtml(), input.effectiveData());
    }

    /**
     * Shared by createInitial and ContractService.previewContract — both need the same
     * PUBLISHED check and the same "fill in registered defaults, then reject if anything
     * required is still missing" resolution, but preview must not create a Contract row.
     */
    @Transactional(readOnly = true)
    EffectiveContractInput prepareInput(Long templateVersionId, Map<String, Object> data) {
        TemplateVersion templateVersion = templateVersionService.getVersion(templateVersionId);
        if (templateVersion.getStatus() != TemplateVersionStatus.PUBLISHED) {
            throw new IllegalArgumentException(
                    "PUBLISHED 상태의 템플릿 버전만 계약 생성에 사용할 수 있습니다. 현재 상태: " + templateVersion.getStatus());
        }
        Map<String, Object> effectiveData = resolveEffectiveData(templateVersionId, data);
        return new EffectiveContractInput(templateVersion, effectiveData);
    }

    /**
     * A registered Variable with no defaultValue is required — if it's also missing from
     * the caller's data, the contract is rejected rather than silently rendering that spot
     * blank (see PLANNING.md 트러블슈팅: "클라이언트 입력값 검증 부족"). One with a
     * defaultValue is optional: missing from data just means "use the default."
     */
    private Map<String, Object> resolveEffectiveData(Long templateVersionId, Map<String, Object> data) {
        List<Variable> variables = variableRepository.findByTemplateVersionId(templateVersionId);
        Map<String, Object> effective = new HashMap<>(data);
        List<String> missing = new ArrayList<>();
        for (Variable variable : variables) {
            String name = variable.getName();
            if (effective.get(name) != null) {
                continue;
            }
            String defaultValue = variable.getDefaultValue();
            if (defaultValue != null && !defaultValue.isBlank()) {
                effective.put(name, defaultValue);
            } else {
                missing.add(name);
            }
        }
        if (!missing.isEmpty()) {
            throw new InvalidRequestException("다음 필수 변수 값이 누락되었습니다: " + String.join(", ", missing));
        }
        return effective;
    }

    @Transactional
    Contract markPending(Long contractId, String objectKey) {
        Contract contract = getContract(contractId);
        contract.markPending(objectKey);
        return contract;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    Contract markGenerationFailed(Long contractId) {
        Contract contract = getContract(contractId);
        contract.markGenerationFailed();
        return contract;
    }

    @Transactional
    Contract approve(Long contractId, Long deciderId) {
        Contract contract = getContract(contractId);
        contract.approve(deciderId);
        return contract;
    }

    @Transactional
    Contract reject(Long contractId, Long deciderId, String reason) {
        Contract contract = getContract(contractId);
        contract.reject(deciderId, reason);
        return contract;
    }

    private Contract getContract(Long contractId) {
        return contractRepository.findById(contractId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 계약입니다. id=" + contractId));
    }
}
