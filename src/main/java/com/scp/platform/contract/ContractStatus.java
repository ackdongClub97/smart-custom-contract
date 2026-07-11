package com.scp.platform.contract;

/**
 * Two unrelated concerns share this one enum, deliberately kept separate by name so they're
 * never confused: GENERATING/GENERATION_FAILED describe the automated PDF-render-and-upload
 * pipeline (system-internal, resolved within a single request); PENDING/COMPLETED/FAILED
 * describe the counterparty's actual approve/reject decision on a contract that already has
 * a real PDF sitting in S3. See Contract#approve / Contract#reject.
 */
public enum ContractStatus {
    GENERATING,
    GENERATION_FAILED,
    PENDING,
    COMPLETED,
    FAILED
}
