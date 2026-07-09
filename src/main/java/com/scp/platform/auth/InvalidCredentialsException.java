package com.scp.platform.auth;

/**
 * Thrown for both "no such email" and "wrong password" with an identical message,
 * so responses don't let a caller enumerate which registered emails exist.
 */
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException(String message) {
        super(message);
    }
}
