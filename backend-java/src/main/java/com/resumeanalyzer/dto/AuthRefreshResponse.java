package com.resumeanalyzer.dto;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record AuthRefreshResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        String name,
        String email
) {}
