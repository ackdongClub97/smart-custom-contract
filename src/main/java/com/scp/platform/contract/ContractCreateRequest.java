package com.scp.platform.contract;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record ContractCreateRequest(
        @NotNull Long templateVersionId,
        @NotNull Long counterpartyId,
        @NotEmpty Map<String, Object> data
) {
}
