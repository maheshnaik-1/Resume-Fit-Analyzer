package com.resumeanalyzer.exception;

public class RefreshTokenConflictException extends RuntimeException {
    public RefreshTokenConflictException(String message) {
        super(message);
    }
}
