package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ChangePasswordResponse(
        String message,
        String accessToken,
        String tokenType,
        long expiresIn
) {}
