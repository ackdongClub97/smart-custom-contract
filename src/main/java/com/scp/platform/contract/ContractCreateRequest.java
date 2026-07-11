package com.scp.platform.contract;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

/**
 * counterpartyEmail, not an id — the counterparty is a person the caller looks up by the
 * email they know them by, not a raw User id they'd have no way to find (see
 * ContractService#createContract, which resolves this to a Long id server-side).
 */
public record ContractCreateRequest(
        @NotNull Long templateVersionId,
        @NotBlank @Email String counterpartyEmail,
        @NotEmpty Map<String, Object> data
) {
}
