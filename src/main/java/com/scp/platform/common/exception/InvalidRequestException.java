package com.scp.platform.common.exception;

/**
 * For request-content validation failures that IllegalArgumentException already covers
 * for "no such entity" lookups elsewhere in this codebase (mapped to 404) — this is 400.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
