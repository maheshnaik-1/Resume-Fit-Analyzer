package com.resumeanalyzer.service;

import com.resumeanalyzer.dto.AtsCalculationResultDto;
import com.resumeanalyzer.dto.ScoreBreakdownDto;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

@Service
public class AtsScoringService {

    public int calculateSkillsScore(int matchedCount, int jobSkillsCount) {
        if (jobSkillsCount <= 0 || matchedCount <= 0) {
            return 0;
        }
        double percentage = ((double) matchedCount / (double) jobSkillsCount) * 100.0;
        return BigDecimal.valueOf(percentage).setScale(0, RoundingMode.HALF_EVEN).intValue();
    }

    public int calculateProjectsScore(int detectedProjectsCount) {
        if (detectedProjectsCount >= 3) {
            return 100;
        } else if (detectedProjectsCount == 2) {
            return 75;
        } else if (detectedProjectsCount == 1) {
            return 50;
        } else {
            return 0;
        }
    }

    public int calculateEducationScore(List<String> detectedEducation) {
        if (detectedEducation != null && !detectedEducation.isEmpty()) {
            return 100;
        }
        return 0;
    }

    public int calculateCertificationScore(List<String> detectedCertifications) {
        int count = detectedCertifications != null ? detectedCertifications.size() : 0;
        if (count >= 3) {
            return 100;
        } else if (count == 2) {
            return 75;
        } else if (count == 1) {
            return 50;
        } else {
            return 0;
        }
    }

    /**
     * Authoritative Role Match percentage calculation:
     * Role Match = (matched required job skills / total required job skills) * 100
     * Rounded consistently to 2 decimal places (HALF_EVEN) and clamped to 0–100.
     */
    public double calculateRoleMatchPercentage(int matchedCount, int jobSkillsCount) {
        if (jobSkillsCount <= 0 || matchedCount <= 0) {
            return 0.0;
        }
        double percentage = ((double) matchedCount / (double) jobSkillsCount) * 100.0;
        double clamped = Math.max(0.0, Math.min(100.0, percentage));
        return BigDecimal.valueOf(clamped).setScale(2, RoundingMode.HALF_EVEN).doubleValue();
    }

    /**
     * V2.0 Authoritative ATS match score (Option B):
     * ATS Score = Role Match Percentage = (matched required job skills / total required job skills) * 100
     * Projects, Education, and Certifications do not contribute mathematically to the final ATS Score.
     */
    public double calculateFinalAtsScore(int matchedCount, int jobSkillsCount) {
        return calculateRoleMatchPercentage(matchedCount, jobSkillsCount);
    }

    public AtsCalculationResultDto calculateAtsScore(
            List<String> matchedSkills,
            List<String> jobSkills,
            List<String> detectedProjects,
            List<String> detectedEducation,
            List<String> detectedCertifications
    ) {
        Set<String> uniqueJobSkills = jobSkills != null ? new LinkedHashSet<>(jobSkills) : Collections.emptySet();
        int jobSkillsCount = uniqueJobSkills.size();
        int matchedCount = 0;
        if (matchedSkills != null && !uniqueJobSkills.isEmpty()) {
            Set<String> uniqueMatched = new LinkedHashSet<>(matchedSkills);
            uniqueMatched.retainAll(uniqueJobSkills);
            matchedCount = uniqueMatched.size();
        }
        int projectsCount = detectedProjects != null ? detectedProjects.size() : 0;

        int skillsScore = calculateSkillsScore(matchedCount, jobSkillsCount);
        int projectsScore = calculateProjectsScore(projectsCount);
        int educationScore = calculateEducationScore(detectedEducation);
        int certificationScore = calculateCertificationScore(detectedCertifications);

        // V2.0 Formula: ATS Score = (matched required job skills / total required job skills) * 100
        double atsScore = calculateFinalAtsScore(matchedCount, jobSkillsCount);

        ScoreBreakdownDto scoreBreakdown = new ScoreBreakdownDto(
                skillsScore,
                projectsScore,
                educationScore,
                certificationScore
        );

        return new AtsCalculationResultDto(atsScore, scoreBreakdown);
    }
}
