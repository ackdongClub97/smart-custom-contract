package com.scp.platform.contract;

import com.scp.platform.auth.User;
import com.scp.platform.auth.UserRepository;
import com.scp.platform.common.exception.InvalidRequestException;
import com.scp.platform.pdf.PdfRenderService;
import com.scp.platform.storage.S3StorageService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * createContract is intentionally NOT @Transactional here — PDF rendering and the S3
 * upload are slow external I/O and must not hold a single DB transaction/connection open
 * across them. The actual persistence boundaries live in ContractLifecycleService instead
 * (see that class for why a render/upload failure still leaves a durable GENERATION_FAILED
 * record).
 */
@Service
@RequiredArgsConstructor
public class ContractService {

    private final ContractRepository contractRepository;
    private final ContractLifecycleService contractLifecycleService;
    private final PdfRenderService pdfRenderService;
    private final S3StorageService s3StorageService;
    private final UserRepository userRepository;

    /**
     * Only gets the contract to PENDING (PDF generated, sitting in S3) — the counterparty
     * still has to approve/reject it (see #approve, #reject) before it's COMPLETED or
     * FAILED. See ContractStatus for why GENERATING/GENERATION_FAILED and
     * PENDING/COMPLETED/FAILED are deliberately separate concerns.
     *
     * The caller supplies the counterparty by email (see ContractCreateRequest) since
     * that's what they'd actually know about the other party, not a raw User id — resolved
     * to the id Contract itself stores (same convention as memberId; see PLANNING.md 8
     * "ERD 설계 포인트").
     */
    public Contract createContract(Long templateVersionId, Long memberId, String counterpartyEmail, Map<String, Object> data) {
        Long counterpartyId = userRepository.findByEmail(counterpartyEmail)
                .map(User::getId)
                .orElseThrow(() -> new InvalidRequestException("존재하지 않는 이메일입니다: " + counterpartyEmail));
        ContractLifecycleService.PendingContract pending =
                contractLifecycleService.createInitial(templateVersionId, memberId, counterpartyId, data);
        Long contractId = pending.contract().getId();
        try {
            String renderedHtml = pdfRenderService.renderHtml(pending.templateHtml(), pending.effectiveData());
            byte[] pdfBytes = pdfRenderService.renderPdf(renderedHtml);
            String objectKey = s3StorageService.uploadPdf(pdfBytes, contractId);
            return contractLifecycleService.markPending(contractId, objectKey);
        } catch (RuntimeException e) {
            contractLifecycleService.markGenerationFailed(contractId);
            throw e;
        }
    }

    /** Only the designated counterparty may approve — see Contract#approve. */
    public Contract approve(Long contractId, Long deciderId) {
        return contractLifecycleService.approve(contractId, deciderId);
    }

    /** Only the designated counterparty may reject, and only with a reason — see Contract#reject. */
    public Contract reject(Long contractId, Long deciderId, String reason) {
        return contractLifecycleService.reject(contractId, deciderId, reason);
    }

    /**
     * Renders the same HTML createContract would, with the same validation (required
     * variables present, template PUBLISHED), but persists nothing — no Contract row, no
     * PDF, no S3 upload. Lets a USER visually confirm the content before actually
     * committing to createContract (PLANNING.md 5.2 "미리보기(HTML 렌더링) 확인").
     */
    public String previewContract(Long templateVersionId, Map<String, Object> data) {
        ContractLifecycleService.EffectiveContractInput input =
                contractLifecycleService.prepareInput(templateVersionId, data);
        return pdfRenderService.renderHtml(input.templateVersion().getHtml(), input.effectiveData());
    }

    public Contract getContract(Long contractId) {
        return contractRepository.findById(contractId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 계약입니다. id=" + contractId));
    }

    /**
     * Checked against pdfUrl rather than a specific status: the PDF is generated and
     * uploaded once, at the GENERATING -> PENDING transition, and never changes again
     * regardless of the counterparty's later decision — so PENDING, COMPLETED, and FAILED
     * (rejected) should all still be downloadable for reference. Only GENERATION_FAILED
     * has no PDF at all.
     */
    public String getDownloadUrl(Long contractId) {
        Contract contract = getContract(contractId);
        if (contract.getPdfUrl() == null) {
            throw new IllegalArgumentException("아직 PDF 생성이 완료되지 않은 계약입니다. id=" + contractId);
        }
        return s3StorageService.generatePresignedDownloadUrl(contract.getPdfUrl());
    }
}
