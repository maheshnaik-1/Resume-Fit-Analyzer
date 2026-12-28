package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.SkillAnalysisResultDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SkillEngineService {

    private final ResumeSectionParserService sectionParserService;

    // Precompiled regex patterns for resume skill detection (alias-aware)
    private static final Map<String, List<Pattern>> RESUME_PATTERNS = new LinkedHashMap<>();

    // Precompiled regex patterns for job description skill detection (canonical-only)
    private static final Map<String, Pattern> JOB_PATTERNS = new LinkedHashMap<>();

    private static final Pattern INTEREST_HOBBY_LINE_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:(?:other|personal|areas?\\s+of)?\\s*interests?(?:\\s*(?:&|and|/)\\s*hobb(?:y|ies))?|hobb(?:y|ies)|leisure|activities)\\s*[:\\-–—]",
            Pattern.CASE_INSENSITIVE
    );

    private static final String INCIDENTAL_CLAUSE_STOP =
            "(?!,\\s*(?:(?:and|but|while|however|whereas|yet|although|though)\\s+)?(?:i\\s+)?(?:have\\s+)?(?:built|building|developed|developing|implemented|implementing|created|creating|maintained|maintaining|managed|managing|optimized|designed|engineered|deployed|configured|integrated|used|using|worked\\s+on|worked\\s+with|working\\s+(?:on|with)|proficient|experienced|skilled|specialized|expertise|strong|expert|hands[- ]on)\\b"
            + "|\\s+(?:and|but|while|however|whereas|yet|although|though)\\s+(?:i\\s+)?(?:have\\s+)?(?:built|building|developed|developing|implemented|implementing|created|creating|maintained|maintaining|managed|managing|optimized|designed|engineered|deployed|configured|integrated|used|using|worked\\s+on|worked\\s+with|working\\s+(?:on|with)|proficient|experienced|skilled|specialized|expertise|strong|expert|hands[- ]on)\\b)[^.;\\n\\r]";

    private static final Pattern INCIDENTAL_MENTION_PATTERN = Pattern.compile(
            "\\b(?:interested\\s+in\\s+(?:learning|exploring|working\\s+with)|interest(?:ed)?\\s+in\\s+learning"
            + "|(?:currently|actively|presently|now|still)\\s+(?:learning|exploring)"
            + "|(?:planning|hoping|aiming|eager|keen|want(?:s|ed|ing)?|looking\\s+(?:forward\\s+)?|aspire|willing)\\s+to\\s+learn(?:ing)?"
            + "|passionate\\s+about|curious\\s+about|hobbies?\\s+include(?:s|d)?)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:attended|participated\\s+in|completed|watched|took|enrolled\\s+in|joined)\\s+(?:a\\s+|an\\s+|the\\s+|online\\s+)?(?:seminar|webinar|workshop|conference|session|talk|lecture|bootcamp|meetup|course)\\s+(?:on|about|in|covering|for|titled)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:exposure\\s+to|exposed\\s+to|familiar\\s+with|familiarity\\s+with\\s+(?:the\\s+concept\\s+of\\s+)?|basic\\s+awareness\\s+of)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:seeking|looking\\s+for)\\s+(?:a\\s+|an\\s+)?(?:role|position|job|opportunity|internship|career)\\s+(?:involving|in|using|with|focused\\s+on|related\\s+to)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:with\\s+)?(?:a\\s+|an\\s+)?(?:strong\\s+)?(?:passion|interest|curiosity|desire|eagerness|enthusiasm)\\s+(?:for|in)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CERT_TITLE_INLINE_PATTERN = Pattern.compile(
            "\\b(?:certified\\s+(?:in|as)|certification\\s+(?:on|in|of)|certificate\\s+(?:on|in|of)|completed\\s+a\\s+course\\s+(?:titled|in|on))\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NON_TECH_METADATA_PATTERN = Pattern.compile(
            "\\b(?:team|corp|corporation|inc\\.?|ltd\\.?|llc|pvt\\.?|limited|workshop|seminar|webinar|conference|hackathon|competition|bootcamp|company|client|department|dept\\.?|ongoing|personal\\s+project|academic\\s+project|mini\\s+project|major\\s+project|jan(?:uary)?|feb(?:ruary)?|mar(?:ch)?|apr(?:il)?|may|jun(?:e)?|jul(?:y)?|aug(?:ust)?|sep(?:tember)?|oct(?:ober)?|nov(?:ember)?|dec(?:ember)?|group|track|batch|cohort|phase|level|semester|term|spring\\s+20\\d{2})\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PARENTHESIZED_TEXT_PATTERN = Pattern.compile(
            "\\(([A-Za-z0-9#+.,/&\\s-]{2,100})\\)"
    );

    private static final Pattern PROJECT_COLON_LIST_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)([A-Za-z0-9#+.&/\\s-]{2,60}):\\s*(.+)$"
    );

    private static final Pattern PROJECT_EXCLUDED_LABEL_PATTERN = Pattern.compile(
            "\\b(?:duration|role|position|team|company|organization|employer|location|client|dates?|timeline|period|links?|url|github|repo|repository|demo|website|summary|overview|objective|description|note|status|size|award|achievement|workshop|seminar|webinar|course|certification|certificate|credential|license|address|contact|phone|tel|mobile|email|mail|grade|class|score|cgpa|gpa|percentage|marks|category|phase|level|section|department|dept)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PROJECT_TECH_STACK_LINE_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:technolog(?:y|ies)|tech(?:\\s+stack)?|tools?(?:\\s*(?:&|and|/)\\s*technologies)?|languages?(?:/(?:database(?:s)?|tools?|frameworks?|platforms?))?|databases?|frameworks?|libraries|environment|stack|frontend|backend|skills?\\s*(?:used)?)\\s*[:\\-–—]\\s*(.*)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern USAGE_ACTION_CLAUSE_PATTERN = Pattern.compile(
            "(?i)\\b(?:using|utilizing|leveraging|via|worked\\s+on|working\\s+on|worked\\s+with|working\\s+with)\\s+([^.;\\n\\r]+)"
            + "|(?i)\\b(?:built|developed|implemented|created|programmed|written|simulated|automated|designed|engineered|deployed|modeled|trained|constructed|configured|integrated|maintained|managed|optimized|analyzed|tested|supported|led|architected|administered|refactored|monitored|executed|troubleshot|resolved|delivered|spearheaded|migrated|containerized|orchestrated|scaled|shipped|contributed\\s+to)\\s+([^.;\\n\\r]+)"
            + "|(?i:\\b(?:in|with)\\s+)([A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z][A-Za-z0-9#+.]*)?(?:\\s*(?:,|&|(?i:and)|/)\\s*[A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z][A-Za-z0-9#+.]*)?)*)(?!(?i)\\s+(?:19\\d{2}|20\\d{2}|semester|term|break|quarter|session|fall|winter|summer|code|transfer|network|bic|message|banking|engineering)\\b)"
    );

    private static final Pattern SUMMARY_SKILL_LINE_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:skills?|technical\\s+skills?|core\\s+competencies|technologies|tools?)\\s*[:\\-–—]\\s*(.*)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SUMMARY_USAGE_CLAUSE_PATTERN = Pattern.compile(
            "(?i)\\b(?:proficient|experienced|skilled|specialized|expertise|background|experience|strong|expert|hands[- ]on)\\s+(?:in|with|as|on)\\s+([^.;\\n\\r]+)"
            + "|(?i)\\b(?:using|utilizing|leveraging|built|developed|implemented|created|maintained|managed|optimized|designed|engineered|deployed|configured|integrated|worked\\s+on|working\\s+with)\\s+([^.;\\n\\r]+)"
            + "|(?i:\\bwith\\s+)([A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z][A-Za-z0-9#+.]*)?(?:\\s*(?:,|&|(?i:and)|/)\\s*[A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z][A-Za-z0-9#+.]*)?)*)"
    );

    private static final Pattern EDUCATION_COURSEWORK_LINE_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:relevant\\s+)?(?:coursework|subjects?|electives?)\\s*[:\\-–—]\\s*(.*)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern HEADER_PROSE_START_PATTERN = Pattern.compile(
            "^(?:seeking|looking|objective|aspiring|passionate|dedicated|enthusiastic|motivated|results[- ]driven|detail[- ]oriented)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern UNSTRUCTURED_PROFICIENCY_PATTERN = Pattern.compile(
            "\\b(?:proficient|experienced|skilled|specialized|expertise|expert|strong|hands[- ]on|demonstrated|working\\s+with|worked\\s+on|worked\\s+with|additional\\s+experience|experience\\s+in|experience\\s+with)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern UNSTRUCTURED_PROSE_STOPWORD_PATTERN = Pattern.compile(
            "\\b(?:i|me|my|we|our|you|your|he|she|they|their|the|a|an|this|that|these|those|is|are|was|were|be|been|being|have|has|had|do|does|did|will|would|could|should|may|might|must|want|wish|hope|plan|seek|seeking|attended|completed|watched|took|enrolled|graduated|joined|read|wrote|spent|studied|studying|learned|recommended|popular|widely|used|about|for|from|during|since|into|onto|through|across|between|while|because|although|however|before|after|last|next|every|some|many|various|several|also|still|just|very|really|always|book|article|paper|video|tutorial|class|project|team|role|position|job|work|industry|years?|months?)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern C_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)(?:flat|block|sector|room|plot|tower|building|gate|apartment|apt|suite|unit|ward|cabin)\\s)"
            + "(?<!(?i)(?:category|phase|level|tier|step|series|group|section|schedule|part|option|form|item|model|appendix|exhibit|figure|table)\\s)"
            + "(?<!(?i)grade:\\s)(?<!(?i)grade\\s)(?<!(?i)class:\\s)(?<!(?i)class\\s)(?<!(?i)type-)(?<!(?i)usb-)(?<!(?i)vitamin\\s)"
            + "(?:C(?![\\w+#]|/[oO]|[)\\]]|[-–—](?:type|usb))|c(?=\\s*(?:programming|language)|/(?:c\\+\\+|cpp)))"
    );

    private static final Pattern SPRING_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)cold\\s)Spring(?![\\w-])(?!(?i)\\s*(?:19\\d{2}|20\\d{2}|semester|term|break|quarter|session|fall|winter|summer))\\b"
    );

    private static final Pattern COMMUNICATION_PATTERN = Pattern.compile(
            "(?<!(?i)electronics\\s*&\\s*)(?<!(?i)electronics\\s+and\\s*)(?<!(?i)tele)(?<!(?i)satellite\\s)(?<!(?i)wireless\\s)(?<!(?i)data\\s)(?<!(?i)mass\\s)(?<!(?i)optical\\s)"
            + "\\bCommunication(?:\\s+Skills?)?\\b(?!(?i)\\s+Engineering)"
    );

    private static final Pattern SWIFT_PATTERN = Pattern.compile(
            "(?<!\\w)Swift(?![\\w-])(?!(?i)\\s*(?:code|transfer|network|bic|message|banking))\\b"
    );

    private static final Pattern ML_PATTERN = Pattern.compile(
            "\\bML\\b|(?i)\\b(?:machine\\s+learning|ai/ml|ml/dl|mlops)\\b|(?i)\\bml\\s+(?:models?|engineers?|pipelines?|algorithms?|training|inference)\\b"
    );

    private static final Pattern DL_PATTERN = Pattern.compile(
            "(?<!(?i)driver'?s?\\s)(?<!(?i)driving\\s)\\bDL\\b(?![\\d-])|(?i)\\b(?:deep\\s+learning|ai/dl|ml/dl)\\b|(?i)\\bdl\\s+(?:models?|engineers?|networks?|training|inference)\\b"
    );

    private static final Pattern DS_PATTERN = Pattern.compile(
            "(?<!(?i)(?:cse|b\\.?tech|m\\.?tech|branch|specialization|nintendo)[\\s(-]*)"
            + "(?i)\\b(?:data\\s+structures?|ds\\s*&\\s*a(?:lgo(?:rithms?)?)?|ds\\s*/\\s*algo(?:rithms?)?|dsa)\\b"
    );

    static {
        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            // Build Resume Patterns (using aliases)
            List<String> aliases = SkillCatalog.getAliasesForSkill(skill);
            List<Pattern> aliasPatterns = new ArrayList<>();
            for (String alias : aliases) {
                if ("C".equals(alias)) {
                    aliasPatterns.add(C_PATTERN);
                } else if ("Spring".equalsIgnoreCase(alias)) {
                    aliasPatterns.add(SPRING_PATTERN);
                } else if ("Communication".equalsIgnoreCase(alias)) {
                    aliasPatterns.add(COMMUNICATION_PATTERN);
                } else if ("Swift".equalsIgnoreCase(alias)) {
                    aliasPatterns.add(SWIFT_PATTERN);
                } else if ("ML".equals(alias)) {
                    aliasPatterns.add(ML_PATTERN);
                } else if ("DL".equals(alias)) {
                    aliasPatterns.add(DL_PATTERN);
                } else if ("DS".equals(alias) || "DS & Algo".equalsIgnoreCase(alias) || "DS/Algo".equalsIgnoreCase(alias)) {
                    aliasPatterns.add(DS_PATTERN);
                } else {
                    aliasPatterns.add(Pattern.compile("(?<!\\w)" + Pattern.quote(alias) + "(?!\\w)", Pattern.CASE_INSENSITIVE));
                }
            }
            RESUME_PATTERNS.put(skill, Collections.unmodifiableList(aliasPatterns));

            // Build Job Description Pattern (canonical name only)
            if ("C".equals(skill)) {
                JOB_PATTERNS.put(skill, C_PATTERN);
            } else if ("Communication".equalsIgnoreCase(skill)) {
                JOB_PATTERNS.put(skill, COMMUNICATION_PATTERN);
            } else if ("Swift".equalsIgnoreCase(skill)) {
                JOB_PATTERNS.put(skill, SWIFT_PATTERN);
            } else {
                JOB_PATTERNS.put(skill, Pattern.compile("(?<!\\w)" + Pattern.quote(skill) + "(?!\\w)", Pattern.CASE_INSENSITIVE));
            }
        }
    }

    public SkillEngineService() {
        this(new ResumeSectionParserService());
    }

    @Autowired
    public SkillEngineService(ResumeSectionParserService sectionParserService) {
        this.sectionParserService = sectionParserService != null ? sectionParserService : new ResumeSectionParserService();
    }

    public List<String> detectResumeSkills(String text) {
        if (text == null || text.isBlank()) {
            return Collections.emptyList();
        }

        Map<String, String> sections = sectionParserService.segmentSections(text);
        String textToScan;
        if (sectionParserService.hasRecognizedSections(sections)) {
            textToScan = collectScannableEvidence(text, sections);
        } else {
            textToScan = collectUnstructuredEvidence(text);
        }

        if (textToScan.isBlank()) {
            return Collections.emptyList();
        }

        Set<String> detected = new HashSet<>();

        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            List<Pattern> patterns = RESUME_PATTERNS.get(skill);
            if (patterns != null) {
                for (Pattern pattern : patterns) {
                    if (pattern.matcher(textToScan).find()) {
                        detected.add(skill);
                        break;
                    }
                }
            }
        }

        return detected.stream().sorted().toList();
    }

    private String collectUnstructuredEvidence(String text) {
        StringBuilder sb = new StringBuilder();
        boolean inExcludedCategory = false;

        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                inExcludedCategory = false;
                continue;
            }
            if (INTEREST_HOBBY_LINE_PATTERN.matcher(line).find()) {
                inExcludedCategory = true;
                continue;
            }
            if (line.matches("(?i)^[A-Za-z0-9/&\\s]{2,40}\\s*[:\\-–—].*")
                    || line.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]]+.*")) {
                inExcludedCategory = false;
            }
            if (inExcludedCategory) {
                continue;
            }

            String cleanLine = stripIncidentalAndCertMentions(line).trim();
            if (cleanLine.isEmpty()) {
                continue;
            }

            // Evaluate sentence-by-sentence so narrative prose does not leak alongside demonstrated clauses
            for (String segment : cleanLine.split("(?<=[.!?])\\s+")) {
                String seg = segment.trim();
                if (seg.isEmpty()) {
                    continue;
                }

                // 1. Explicit skill / tech-stack label (e.g. "Languages: C, Java", "Tech Stack: React, SQL")
                if (PROJECT_TECH_STACK_LINE_PATTERN.matcher(seg).matches()
                        || SUMMARY_SKILL_LINE_PATTERN.matcher(seg).matches()) {
                    sb.append(seg).append("\n");
                    continue;
                }

                // 2. Colon-delimited project/metadata line (excluding non-tech metadata labels)
                Matcher colonMatcher = PROJECT_COLON_LIST_PATTERN.matcher(seg);
                boolean matchedExcludedLabel = false;
                if (colonMatcher.matches()) {
                    String label = colonMatcher.group(1).trim();
                    String rest = colonMatcher.group(2).trim();
                    if (PROJECT_EXCLUDED_LABEL_PATTERN.matcher(label).find()) {
                        matchedExcludedLabel = true;
                    } else if (!NON_TECH_METADATA_PATTERN.matcher(label).find()
                            && !NON_TECH_METADATA_PATTERN.matcher(rest).find()
                            && !rest.isEmpty()) {
                        sb.append(rest).append("\n");
                    }
                }
                if (matchedExcludedLabel) {
                    continue;
                }

                // 3. Pipe-delimited technical segments (filtering generic metadata)
                if (seg.contains("|")) {
                    String[] parts = seg.split("\\|");
                    for (int i = 1; i < parts.length; i++) {
                        String part = parts[i].trim();
                        if (!part.isEmpty() && !NON_TECH_METADATA_PATTERN.matcher(part).find()) {
                            sb.append(part).append("\n");
                        }
                    }
                }

                // 4. Parenthesized tech lists (filtering generic metadata)
                Matcher parenMatcher = PARENTHESIZED_TEXT_PATTERN.matcher(seg);
                while (parenMatcher.find()) {
                    String inside = parenMatcher.group(1).trim();
                    if (!NON_TECH_METADATA_PATTERN.matcher(inside).find()) {
                        sb.append(inside).append("\n");
                    }
                }

                // 5. Explicit proficiency / usage / action clauses
                boolean hasClauseEvidence = false;
                if (!HEADER_PROSE_START_PATTERN.matcher(seg).find()
                        && UNSTRUCTURED_PROFICIENCY_PATTERN.matcher(seg).find()) {
                    sb.append(seg).append("\n");
                    hasClauseEvidence = true;
                } else {
                    Matcher actionMatcher = USAGE_ACTION_CLAUSE_PATTERN.matcher(seg);
                    while (actionMatcher.find()) {
                        for (int g = 1; g <= actionMatcher.groupCount(); g++) {
                            String group = actionMatcher.group(g);
                            if (group != null && !group.isBlank()) {
                                sb.append(group.trim()).append("\n");
                                hasClauseEvidence = true;
                            }
                        }
                    }
                    Matcher summaryMatcher = SUMMARY_USAGE_CLAUSE_PATTERN.matcher(seg);
                    while (summaryMatcher.find()) {
                        for (int g = 1; g <= summaryMatcher.groupCount(); g++) {
                            String group = summaryMatcher.group(g);
                            if (group != null && !group.isBlank()) {
                                sb.append(group.trim()).append("\n");
                                hasClauseEvidence = true;
                            }
                        }
                    }
                }

                // 6. Concise skill list (comma-delimited or short token list without prose stopwords)
                if (!hasClauseEvidence && looksLikeSkillList(seg)) {
                    sb.append(seg).append("\n");
                }
            }
        }

        return sb.toString();
    }

    private boolean looksLikeSkillList(String segment) {
        if (segment == null || segment.isBlank()) {
            return false;
        }
        String trimmed = segment.replaceAll("[,;.!?]+$", "").trim();
        if (trimmed.isEmpty()) {
            return false;
        }
        if (UNSTRUCTURED_PROSE_STOPWORD_PATTERN.matcher(trimmed).find()) {
            return false;
        }
        if (HEADER_PROSE_START_PATTERN.matcher(trimmed).find()) {
            return false;
        }
        if (trimmed.contains(",")) {
            return true;
        }
        String[] tokens = trimmed.split("\\s+");
        return tokens.length <= 8;
    }

    private String stripIncidentalMentions(String line) {
        if (line == null || line.isBlank()) {
            return "";
        }
        return INCIDENTAL_MENTION_PATTERN.matcher(line).replaceAll(" ");
    }

    private String stripIncidentalAndCertMentions(String line) {
        if (line == null || line.isBlank()) {
            return "";
        }
        String stripped = INCIDENTAL_MENTION_PATTERN.matcher(line).replaceAll(" ");
        return CERT_TITLE_INLINE_PATTERN.matcher(stripped).replaceAll(" ");
    }

    private String collectScannableEvidence(String text, Map<String, String> sections) {
        StringBuilder sb = new StringBuilder();

        // 1. Explicit Skills Section (excluding interest/hobby lines, continuations, and incidental mentions)
        if (sections.containsKey(ResumeSectionParserService.SECTION_SKILLS)) {
            String skillsText = sections.get(ResumeSectionParserService.SECTION_SKILLS);
            if (skillsText != null) {
                boolean inExcludedCategory = false;
                for (String rawLine : skillsText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) {
                        inExcludedCategory = false;
                        continue;
                    }

                    if (INTEREST_HOBBY_LINE_PATTERN.matcher(line).find()) {
                        inExcludedCategory = true;
                        continue; // Exclude "Other Interests: ...", "Interests & Hobbies: ..."
                    }

                    // A new labeled category (e.g. "Languages:", "Databases:") or bullet ends the excluded block
                    if (line.matches("(?i)^[A-Za-z0-9/&\\s]{2,40}\\s*[:\\-–—].*")
                            || line.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]]+.*")) {
                        inExcludedCategory = false;
                    }

                    if (inExcludedCategory) {
                        continue;
                    }

                    String cleanLine = stripIncidentalAndCertMentions(line).trim();
                    if (!cleanLine.isEmpty()) {
                        sb.append(cleanLine).append("\n");
                    }
                }
            }
        }

        // 2. Projects and Experience Sections (explicit tech stack lines + filtered metadata + usage action clauses)
        for (String secKey : List.of(ResumeSectionParserService.SECTION_PROJECTS, ResumeSectionParserService.SECTION_EXPERIENCE)) {
            if (sections.containsKey(secKey)) {
                String secText = sections.get(secKey);
                if (secText != null) {
                    for (String rawLine : secText.split("\\r?\\n")) {
                        String line = rawLine.trim();
                        if (line.isEmpty()) continue;

                        String cleanLine = stripIncidentalAndCertMentions(line).trim();
                        if (cleanLine.isEmpty()) continue;

                        // Check for explicit metadata/tech-stack lines (e.g. "Languages/Database: Java, React...")
                        Matcher stackMatcher = PROJECT_TECH_STACK_LINE_PATTERN.matcher(cleanLine);
                        if (stackMatcher.matches()) {
                            sb.append(cleanLine).append("\n");
                            continue;
                        }

                        // Check for colon-delimited project entries e.g. "Order API: Java, Spring Boot"
                        // and skip non-tech metadata lines (e.g. "Duration: ...", "Address: ...", "Grade: ...")
                        Matcher colonMatcher = PROJECT_COLON_LIST_PATTERN.matcher(cleanLine);
                        if (colonMatcher.matches()) {
                            String label = colonMatcher.group(1).trim();
                            String rest = colonMatcher.group(2).trim();
                            if (PROJECT_EXCLUDED_LABEL_PATTERN.matcher(label).find()) {
                                continue;
                            }
                            if (!NON_TECH_METADATA_PATTERN.matcher(label).find()
                                    && !NON_TECH_METADATA_PATTERN.matcher(rest).find()
                                    && !rest.isEmpty()) {
                                sb.append(rest).append("\n");
                            }
                        }

                        // Check for delimited segments on title/meta lines e.g. "Project Title | C++, ROS"
                        if (cleanLine.contains("|")) {
                            String[] parts = cleanLine.split("\\|");
                            for (int i = 1; i < parts.length; i++) {
                                String segment = parts[i].trim();
                                if (!segment.isEmpty() && !NON_TECH_METADATA_PATTERN.matcher(segment).find()) {
                                    sb.append(segment).append("\n");
                                }
                            }
                        }

                        // Check for parenthesized tech list e.g. "(Java, Spring Boot, SQLite)"
                        Matcher parenMatcher = PARENTHESIZED_TEXT_PATTERN.matcher(cleanLine);
                        while (parenMatcher.find()) {
                            String inside = parenMatcher.group(1).trim();
                            if (!NON_TECH_METADATA_PATTERN.matcher(inside).find()) {
                                sb.append(inside).append("\n");
                            }
                        }

                        // Check for explicit usage action clauses
                        Matcher actionMatcher = USAGE_ACTION_CLAUSE_PATTERN.matcher(cleanLine);
                        while (actionMatcher.find()) {
                            for (int g = 1; g <= actionMatcher.groupCount(); g++) {
                                String group = actionMatcher.group(g);
                                if (group != null && !group.isBlank()) {
                                    sb.append(group.trim()).append("\n");
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Summary Section (explicit skills lines or proficiency/usage clauses only)
        if (sections.containsKey(ResumeSectionParserService.SECTION_SUMMARY)) {
            String summaryText = sections.get(ResumeSectionParserService.SECTION_SUMMARY);
            if (summaryText != null) {
                for (String rawLine : summaryText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) continue;

                    String cleanLine = stripIncidentalAndCertMentions(line).trim();
                    if (cleanLine.isEmpty()) continue;

                    Matcher skillLineMatcher = SUMMARY_SKILL_LINE_PATTERN.matcher(cleanLine);
                    if (skillLineMatcher.matches()) {
                        sb.append(cleanLine).append("\n");
                        continue;
                    }

                    Matcher usageMatcher = SUMMARY_USAGE_CLAUSE_PATTERN.matcher(cleanLine);
                    while (usageMatcher.find()) {
                        for (int g = 1; g <= usageMatcher.groupCount(); g++) {
                            String group = usageMatcher.group(g);
                            if (group != null && !group.isBlank()) {
                                sb.append(group.trim()).append("\n");
                            }
                        }
                    }
                }
            }
        }

        // 4. Header / Preamble Section (concise taglines/headlines; prose gated by conservative evidence rules)
        if (sections.containsKey(ResumeSectionParserService.SECTION_HEADER)) {
            String headerText = sections.get(ResumeSectionParserService.SECTION_HEADER);
            if (headerText != null) {
                for (String rawLine : headerText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) continue;

                    // Skip pure contact info lines
                    if (line.matches("(?i)^(?:address|contact(?:\\s+no)?|phone|tel|mobile|mail(?:\\s+id)?|email|linkedin|github|portfolio|website)\\s*[:\\-–—].*")) {
                        continue;
                    }

                    if (INTEREST_HOBBY_LINE_PATTERN.matcher(line).find()) {
                        continue;
                    }

                    String headerEvidence = collectUnstructuredEvidence(line);
                    if (!headerEvidence.isBlank()) {
                        sb.append(headerEvidence);
                    }
                }
            }
        }

        // 5. Education Section (explicitly labeled relevant coursework, subjects, or electives only)
        if (sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION)) {
            String eduText = sections.get(ResumeSectionParserService.SECTION_EDUCATION);
            if (eduText != null) {
                for (String rawLine : eduText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) continue;

                    String cleanLine = stripIncidentalAndCertMentions(line).trim();
                    if (cleanLine.isEmpty()) continue;

                    Matcher cwMatcher = EDUCATION_COURSEWORK_LINE_PATTERN.matcher(cleanLine);
                    if (cwMatcher.find()) {
                        String coursework = cwMatcher.group(1);
                        if (coursework != null && !coursework.isBlank()) {
                            sb.append(coursework.trim()).append("\n");
                        }
                    }
                }
            }
        }

        return sb.toString();
    }

    public List<String> detectJobSkills(String jobDescription) {
        if (jobDescription == null || jobDescription.isBlank()) {
            return Collections.emptyList();
        }

        List<String> jobSkills = new ArrayList<>();

        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            Pattern pattern = JOB_PATTERNS.get(skill);
            if (pattern != null && pattern.matcher(jobDescription).find()) {
                jobSkills.add(skill);
            }
        }

        return jobSkills;
    }

    public List<String> calculateMatchedSkills(List<String> jobSkills, List<String> detectedSkills) {
        if (jobSkills == null || jobSkills.isEmpty() || detectedSkills == null || detectedSkills.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> detectedSet = new HashSet<>(detectedSkills);
        return jobSkills.stream()
                .filter(detectedSet::contains)
                .toList();
    }

    public List<String> calculateMissingSkills(List<String> jobSkills, List<String> detectedSkills) {
        if (jobSkills == null || jobSkills.isEmpty()) {
            return Collections.emptyList();
        }

        Set<String> detectedSet = detectedSkills != null ? new HashSet<>(detectedSkills) : Collections.emptySet();
        return jobSkills.stream()
                .filter(skill -> !detectedSet.contains(skill))
                .toList();
    }

    public SkillAnalysisResultDto analyze(String resumeText, String jobDescription) {
        List<String> detectedSkills = detectResumeSkills(resumeText);
        List<String> jobSkills = detectJobSkills(jobDescription);
        List<String> matchedSkills = calculateMatchedSkills(jobSkills, detectedSkills);
        List<String> missingSkills = calculateMissingSkills(jobSkills, detectedSkills);

        return new SkillAnalysisResultDto(
                detectedSkills,
                jobSkills,
                matchedSkills,
                missingSkills
        );
    }
}
