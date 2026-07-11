package com.scp.platform.templateversion;

/**
 * Rendered HTML only — nothing is persisted. Unlike ContractPreviewResponse (which fills in
 * real contract data and requires PUBLISHED), this works at any status and every
 * {{variableName}} placeholder is filled with its own name, since there's no real contract
 * data yet at REVIEW/APPROVE time — see TemplateVersionService#previewRendering.
 */
public record TemplateVersionPreviewResponse(String renderedHtml) {
}
