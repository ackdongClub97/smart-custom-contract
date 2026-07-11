package com.scp.platform.contract;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/contracts")
@Tag(name = "Contract", description = "계약 생성/조회/다운로드, 상대방 승인/거부")
public class ContractController {

    private final ContractService contractService;

    /** Only reaches PENDING here — see ContractService#createContract. */
    @PostMapping
    public ResponseEntity<ContractResponse> createContract(
            @AuthenticationPrincipal Long userId, @Valid @RequestBody ContractCreateRequest request) {
        Contract contract = contractService.createContract(
                request.templateVersionId(), userId, request.counterpartyEmail(), request.data());
        return ResponseEntity.status(HttpStatus.CREATED).body(ContractResponse.of(contract));
    }

    /**
     * Call this before createContract to double-check the rendered content is correct —
     * same validation (PUBLISHED template, all required variables present), but nothing
     * is persisted (see ContractService#previewContract).
     */
    @PostMapping("/preview")
    public ContractPreviewResponse preview(@Valid @RequestBody ContractPreviewRequest request) {
        String renderedHtml = contractService.previewContract(request.templateVersionId(), request.data());
        return new ContractPreviewResponse(renderedHtml);
    }

    /** Only the designated counterparty (Contract#counterpartyId) may call this — see Contract#approve/#reject. */
    @PatchMapping("/{id}/status")
    public ContractResponse decide(
            @AuthenticationPrincipal Long userId,
            @PathVariable Long id,
            @Valid @RequestBody ContractDecisionRequest request) {
        Contract result = switch (request.action()) {
            case APPROVE -> contractService.approve(id, userId);
            case REJECT -> contractService.reject(id, userId, request.reason());
        };
        return ContractResponse.of(result);
    }

    @GetMapping("/{id}")
    public ContractResponse getContract(@PathVariable Long id) {
        return ContractResponse.of(contractService.getContract(id));
    }

    @GetMapping("/{id}/download")
    public ResponseEntity<Void> download(@PathVariable Long id) {
        String presignedUrl = contractService.getDownloadUrl(id);
        return ResponseEntity.status(HttpStatus.FOUND)
                .header("Location", presignedUrl)
                .build();
    }
}
