package com.scp.platform.contract;

import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/contracts")
@Tag(name = "Contract", description = "계약 생성/조회/다운로드")
public class ContractController {

    private final ContractService contractService;

    @PostMapping
    public ResponseEntity<ContractResponse> createContract(
            @AuthenticationPrincipal Long userId, @Valid @RequestBody ContractCreateRequest request) {
        Contract contract = contractService.createContract(
                request.templateVersionId(), userId, request.data());
        return ResponseEntity.status(HttpStatus.CREATED).body(ContractResponse.of(contract));
    }

    /**
     * Call this before createContract to double-check the rendered content is correct —
     * same validation (PUBLISHED template, all required variables present), but nothing
     * is persisted (see ContractService#previewContract).
     */
    @PostMapping("/preview")
    public ContractPreviewResponse preview(@Valid @RequestBody ContractCreateRequest request) {
        String renderedHtml = contractService.previewContract(request.templateVersionId(), request.data());
        return new ContractPreviewResponse(renderedHtml);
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
