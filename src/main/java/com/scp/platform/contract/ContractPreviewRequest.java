package com.scp.platform.contract;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/** Split from ContractCreateRequest: preview never persists a Contract, so it has no
 * counterpartyId to collect. */
public record ContractPreviewRequest(
        @NotNull Long templateVersionId,
        @NotEmpty Map<String, Object> data
) {
}
