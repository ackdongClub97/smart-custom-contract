package com.scp.platform.contract;

import com.scp.platform.pdf.PdfRenderService;
import com.scp.platform.storage.S3StorageService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * createContract is intentionally NOT @Transactional here — PDF rendering and the S3
 * upload are slow external I/O and must not hold a single DB transaction/connection open
 * across them. The actual persistence boundaries live in ContractLifecycleService instead
 * (see that class for why a render/upload failure still leaves a durable FAILED record).
 */
@Service
@RequiredArgsConstructor
public class ContractService {

    private final ContractRepository contractRepository;
    private final ContractLifecycleService contractLifecycleService;
    private final PdfRenderService pdfRenderService;
    private final S3StorageService s3StorageService;

    public Contract createContract(Long templateVersionId, Long memberId, Map<String, Object> data) {
        ContractLifecycleService.PendingContract pending =
                contractLifecycleService.createPending(templateVersionId, memberId);
        Long contractId = pending.contract().getId();
        try {
            String renderedHtml = pdfRenderService.renderHtml(pending.templateHtml(), data);
            byte[] pdfBytes = pdfRenderService.renderPdf(renderedHtml);
            String objectKey = s3StorageService.uploadPdf(pdfBytes, contractId);
            return contractLifecycleService.markCompleted(contractId, objectKey);
        } catch (RuntimeException e) {
            contractLifecycleService.markFailed(contractId);
            throw e;
        }
    }

    public Contract getContract(Long contractId) {
        return contractRepository.findById(contractId)
                .orElseThrow(() -> new IllegalArgumentException("존재하지 않는 계약입니다. id=" + contractId));
    }

    public String getDownloadUrl(Long contractId) {
        Contract contract = getContract(contractId);
        if (contract.getStatus() != ContractStatus.COMPLETED) {
            throw new IllegalArgumentException("아직 PDF 생성이 완료되지 않은 계약입니다. id=" + contractId);
        }
        return s3StorageService.generatePresignedDownloadUrl(contract.getPdfUrl());
    }
}
