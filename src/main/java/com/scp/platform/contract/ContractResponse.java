package com.scp.platform.contract;

import java.time.LocalDateTime;

/** templateVersion flattened to templateVersionId — see TemplateVersionResponse for why. */
public record ContractResponse(
        Long id,
        Long templateVersionId,
        Long memberId,
        String pdfUrl,
        ContractStatus status,
        LocalDateTime createdAt
) {
    public static ContractResponse of(Contract c) {
        return new ContractResponse(
                c.getId(),
                c.getTemplateVersion().getId(),
                c.getMemberId(),
                c.getPdfUrl(),
                c.getStatus(),
                c.getCreatedAt()
        );
    }
}
