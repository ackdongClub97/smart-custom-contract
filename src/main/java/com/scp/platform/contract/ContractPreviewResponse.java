package com.scp.platform.contract;

/** Rendered HTML only — no Contract row, PDF, or S3 object is created for a preview. */
public record ContractPreviewResponse(String renderedHtml) {
}
