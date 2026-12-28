package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record SignupResponse(
        String message,
        String name,
        String email,
        String accessToken,
        String tokenType,
        Long expiresIn
) {
    public SignupResponse(String message) {
        this(message, null, null, null, null, null);
    }
}
