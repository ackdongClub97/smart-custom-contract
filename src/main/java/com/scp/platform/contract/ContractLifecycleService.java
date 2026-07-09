package com.scp.platform.contract;

import com.scp.platform.templateversion.TemplateVersion;
import com.scp.platform.templateversion.TemplateVersionService;
import com.scp.platform.templateversion.TemplateVersionStatus;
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
 * back its own step — it can no longer undo the createPending() row, and markFailed uses
 * REQUIRES_NEW so the FAILED record commits even though the caller is about to propagate
 * the exception (which would otherwise roll back whatever transaction is in scope there).
 */
@Service
@RequiredArgsConstructor
class ContractLifecycleService {

    private final ContractRepository contractRepository;
    private final TemplateVersionService templateVersionService;

    record PendingContract(Contract contract, String templateHtml) {}

    @Transactional
    PendingContract createPending(Long templateVersionId, Long memberId) {
        TemplateVersion templateVersion = templateVersionService.getVersion(templateVersionId);
        if (templateVersion.getStatus() != TemplateVersionStatus.PUBLISHED) {
            throw new IllegalArgumentException(
                    "PUBLISHED 상태의 템플릿 버전만 계약 생성에 사용할 수 있습니다. 현재 상태: " + templateVersion.getStatus());
        }
        Contract contract = contractRepository.save(new Contract(templateVersion, memberId));
        return new PendingContract(contract, templateVersion.getHtml());
    }

    @Transactional
    Contract markCompleted(Long contractId, String objectKey) {
        Contract contract = getContract(contractId);
        contract.markCompleted(objectKey);
        return contract;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    Contract markFailed(Long contractId) {
        Contract contract = getContract(contractId);
        contract.markFailed();
        return contract;
    }

    private Contract getContract(Long contractId) {
        return contractRepository.findById(contractId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 계약입니다. id=" + contractId));
    }
}
