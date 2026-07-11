package com.scp.platform.contract;

import jakarta.validation.constraints.NotNull;

/**
 * The decider is always the authenticated principal (see ContractController), never a
 * client-supplied id — otherwise Contract#requireCounterparty could be bypassed just by
 * lying about who's making the request. reason is only required when action is REJECT
 * (validated in Contract#reject).
 */
public record ContractDecisionRequest(
        @NotNull ContractDecisionAction action,
        String reason
) {
    public enum ContractDecisionAction {
        APPROVE, REJECT
    }
}
