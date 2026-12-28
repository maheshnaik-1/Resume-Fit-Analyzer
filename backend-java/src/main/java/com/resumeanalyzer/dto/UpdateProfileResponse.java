package com.resumeanalyzer.dto;

public record UpdateProfileResponse(
        String message,
        String name,
        String email,
        boolean emailChanged
) {}
