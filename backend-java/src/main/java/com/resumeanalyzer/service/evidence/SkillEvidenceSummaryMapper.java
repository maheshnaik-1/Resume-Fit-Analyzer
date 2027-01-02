package com.resumeanalyzer.service.evidence;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.SkillEvidenceSummaryDto;
import com.resumeanalyzer.service.ResumeSectionParserService;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Pure, stateless sanitizer that maps an internal {@link SkillEvidenceLedger} into
 * privacy-safe {@link SkillEvidenceSummaryDto} records using explicit allow-lists
 * and fixed server-side explanation templates.
 * <p>
 * Never forwards {@code matchedText}, {@code sourceLine}, {@code aliasRule},
 * {@code guardRuleId}, regexes, or unapproved strings.
 */
public final class SkillEvidenceSummaryMapper {

    public static final Set<String> APPROVED_SOURCE_SECTIONS = Set.of(
            ResumeSectionParserService.SECTION_SKILLS,
            ResumeSectionParserService.SECTION_PROJECTS,
            ResumeSectionParserService.SECTION_EXPERIENCE,
            ResumeSectionParserService.SECTION_SUMMARY,
            ResumeSectionParserService.SECTION_HEADER,
            ResumeSectionParserService.SECTION_EDUCATION,
            ResumeSectionParserService.SECTION_CERTIFICATIONS,
            "UNSTRUCTURED"
    );

    public static final Set<String> APPROVED_REASON_CODES = Set.of(
            "SKILLS_SECTION",
            "TECH_STACK_LINE",
            "COLON_METADATA",
            "PIPE_SEGMENT",
            "PARENTHESIZED_LIST",
            "ACTION_CLAUSE",
            "KEYWORD_LABEL",
            "SUMMARY_SKILL_LINE",
            "SUMMARY_USAGE_CLAUSE",
            "RELEVANT_COURSEWORK",
            "CERTIFICATIONS_SECTION",
            "EXPLICIT_SKILL_LABEL",
            "PROFICIENCY_CLAUSE",
            "CONCISE_SKILL_LIST",
            "ORG_OWNERSHIP",
            "TEAM_OWNERSHIP",
            "NEGATED_EXPERIENCE",
            "INCIDENTAL_MENTION",
            "INLINE_CERT",
            "DEMONSTRATED_EVIDENCE",
            "DECLARED_EVIDENCE",
            "AMBIGUOUS_CONTEXT",
            "OBJECTIVE_STATEMENT",
            "NON_PERSONAL_OWNERSHIP"
    );

    private static final Set<String> APPROVED_CANONICAL_SKILLS = Set.copyOf(SkillCatalog.CANONICAL_SKILLS);

    private SkillEvidenceSummaryMapper() {
    }

    public static List<SkillEvidenceSummaryDto> toSummaries(SkillEvidenceLedger ledger) {
        if (ledger == null || ledger.bySkill().isEmpty()) {
            return List.of();
        }
        List<SkillEvidenceSummaryDto> summaries = new ArrayList<>(ledger.bySkill().size());
        for (Map.Entry<String, AggregatedSkillEvidence> entry : ledger.bySkill().entrySet()) {
            String canonicalSkill = entry.getKey();
            if (!APPROVED_CANONICAL_SKILLS.contains(canonicalSkill)) {
                continue;
            }
            AggregatedSkillEvidence aggregated = entry.getValue();
            SkillEvidenceRecord representative = findRepresentativeRecord(aggregated);
            if (representative == null) {
                continue;
            }

            EvidenceTier tier = aggregated.strongestTier();
            String safeSection = sanitizeSourceSection(representative.sourceSection());
            String safeReason = sanitizeReasonCode(representative.reasonCode(), tier, safeSection);
            String explanation = resolveExplanation(tier, safeReason);
            String evidenceCategory = resolveEvidenceCategory(tier, safeReason, safeSection);

            summaries.add(new SkillEvidenceSummaryDto(
                    canonicalSkill,
                    tier.name(),
                    safeSection,
                    aggregated.countsTowardMatch(),
                    safeReason,
                    explanation,
                    evidenceCategory
            ));
        }
        return List.copyOf(summaries);
    }

    private static SkillEvidenceRecord findRepresentativeRecord(AggregatedSkillEvidence aggregated) {
        EvidenceTier strongest = aggregated.strongestTier();
        for (SkillEvidenceRecord record : aggregated.records()) {
            if (record.evidenceTier() == strongest) {
                return record;
            }
        }
        return aggregated.records().isEmpty() ? null : aggregated.records().get(0);
    }

    private static String sanitizeSourceSection(String sourceSection) {
        if (sourceSection != null && APPROVED_SOURCE_SECTIONS.contains(sourceSection)) {
            return sourceSection;
        }
        return ResumeSectionParserService.SECTION_OTHER;
    }

    private static String sanitizeReasonCode(String reasonCode, EvidenceTier tier, String safeSection) {
        if (reasonCode != null && APPROVED_REASON_CODES.contains(reasonCode)) {
            return reasonCode;
        }
        return switch (tier) {
            case DEMONSTRATED -> "DEMONSTRATED_EVIDENCE";
            case DECLARED_SKILL -> ResumeSectionParserService.SECTION_SKILLS.equals(safeSection)
                    ? "SKILLS_SECTION"
                    : "DECLARED_EVIDENCE";
            case COURSEWORK_ONLY -> "RELEVANT_COURSEWORK";
            case CERTIFICATION_MENTION -> ResumeSectionParserService.SECTION_CERTIFICATIONS.equals(safeSection)
                    ? "CERTIFICATIONS_SECTION"
                    : "INLINE_CERT";
            case AMBIGUOUS_HOLD -> "AMBIGUOUS_CONTEXT";
            case KEYWORD_ONLY -> "KEYWORD_LABEL";
            case OBJECTIVE_ONLY -> "OBJECTIVE_STATEMENT";
            case ASPIRATIONAL -> "INCIDENTAL_MENTION";
            case EXCLUDED_OWNERSHIP -> "NON_PERSONAL_OWNERSHIP";
        };
    }

    private static String resolveExplanation(EvidenceTier tier, String reasonCode) {
        return switch (tier) {
            case DEMONSTRATED -> switch (reasonCode) {
                case "TECH_STACK_LINE" -> "Listed in a project or experience technology stack.";
                case "ACTION_CLAUSE" -> "Referenced in an action-oriented project or experience statement.";
                case "SUMMARY_USAGE_CLAUSE" -> "Referenced in a usage statement within the summary section.";
                case "PROFICIENCY_CLAUSE" -> "Referenced in a proficiency statement.";
                case "COLON_METADATA" -> "Listed in structured technical metadata.";
                case "PIPE_SEGMENT" -> "Listed in a pipe-delimited technical stack segment.";
                case "PARENTHESIZED_LIST" -> "Listed in a parenthesized technology list.";
                default -> "Supported by demonstrated usage evidence in the resume.";
            };
            case DECLARED_SKILL -> switch (reasonCode) {
                case "SKILLS_SECTION" -> "Explicitly listed in the skills section.";
                case "SUMMARY_SKILL_LINE" -> "Explicitly listed in a summary skills line.";
                case "EXPLICIT_SKILL_LABEL" -> "Explicitly listed under a technical skills label.";
                case "CONCISE_SKILL_LIST" -> "Listed in a concise technical skills list.";
                case "COLON_METADATA" -> "Listed in structured technical metadata.";
                case "PIPE_SEGMENT" -> "Listed in a pipe-delimited technical list.";
                case "PARENTHESIZED_LIST" -> "Listed in a parenthesized technology list.";
                default -> "Explicitly declared as a skill in the resume.";
            };
            case COURSEWORK_ONLY -> "Listed under relevant coursework in the education section.";
            case CERTIFICATION_MENTION -> switch (reasonCode) {
                case "CERTIFICATIONS_SECTION" -> "Mentioned in the certifications section; not counted as demonstrated skill evidence.";
                case "INLINE_CERT" -> "Mentioned in a certification or course title; not counted as demonstrated skill evidence.";
                default -> "Mentioned only in a certification context; not counted as demonstrated skill evidence.";
            };
            case AMBIGUOUS_HOLD -> "Held due to ambiguous ownership or context; not counted toward match.";
            case KEYWORD_ONLY -> "Appeared only under a generic Keywords label; not counted toward match.";
            case OBJECTIVE_ONLY -> "Mentioned only in a career objective statement; not counted toward match.";
            case ASPIRATIONAL -> "Mentioned in an aspirational or incidental context; not counted toward match.";
            case EXCLUDED_OWNERSHIP -> switch (reasonCode) {
                case "ORG_OWNERSHIP" -> "Mentioned in an organization-level context rather than personal work; not counted toward match.";
                case "TEAM_OWNERSHIP" -> "Mentioned in a team-owned context rather than personal work; not counted toward match.";
                case "NEGATED_EXPERIENCE" -> "Explicitly stated as lacking experience in the resume; not counted toward match.";
                default -> "Mentioned in a non-personal ownership context; not counted toward match.";
            };
        };
    }

    /**
     * Maps approved tier/reason/section combinations onto deterministic, non-probabilistic
     * explainability categories. Unknown or inconsistent combinations fall back conservatively
     * to {@code INSUFFICIENT} and are never elevated to {@code STRONG} or {@code MODERATE}.
     */
    static String resolveEvidenceCategory(EvidenceTier tier, String safeReason, String safeSection) {
        if (tier == null) {
            return "INSUFFICIENT";
        }
        return switch (tier) {
            case DEMONSTRATED -> (ResumeSectionParserService.SECTION_EXPERIENCE.equals(safeSection)
                    || ResumeSectionParserService.SECTION_PROJECTS.equals(safeSection)
                    || ResumeSectionParserService.SECTION_SUMMARY.equals(safeSection))
                    ? "STRONG"
                    : "INSUFFICIENT";
            case DECLARED_SKILL, COURSEWORK_ONLY -> APPROVED_SOURCE_SECTIONS.contains(safeSection)
                    ? "MODERATE"
                    : "INSUFFICIENT";
            case CERTIFICATION_MENTION, KEYWORD_ONLY, OBJECTIVE_ONLY, ASPIRATIONAL -> "WEAK";
            case AMBIGUOUS_HOLD -> "INSUFFICIENT";
            case EXCLUDED_OWNERSHIP -> {
                if ("NEGATED_EXPERIENCE".equals(safeReason)) {
                    yield "NEGATED";
                }
                if ("ORG_OWNERSHIP".equals(safeReason)
                        || "TEAM_OWNERSHIP".equals(safeReason)
                        || "NON_PERSONAL_OWNERSHIP".equals(safeReason)) {
                    yield "THIRD_PARTY";
                }
                yield "INSUFFICIENT";
            }
        };
    }
}
