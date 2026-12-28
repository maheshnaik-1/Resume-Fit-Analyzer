package com.resumeanalyzer.dto;

public record SkillFrequencyDto(
        String skill,
        long count,
        double percentage
) {}
