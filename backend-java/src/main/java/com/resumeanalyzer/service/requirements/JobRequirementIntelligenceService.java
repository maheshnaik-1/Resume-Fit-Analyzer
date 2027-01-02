package com.resumeanalyzer.service.requirements;

import com.resumeanalyzer.service.ResumeSectionParserService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Month;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Deterministic Phase 3.9 Job Description Requirement & Experience Intelligence service.
 * <p>
 * Extracts experience, education, and certification requirements with explicit
 * {@link RequirementLevel} classification ({@code MANDATORY}, {@code PREFERRED},
 * {@code UNSPECIFIED}, {@code NEGATED}) and compares them against evidence actually
 * present in a resume without altering ATS Option B scoring, SkillCatalog, RoleCatalog,
 * or existing API response contracts.
 */
@Service
public class JobRequirementIntelligenceService {

    private static final int MAX_REASONABLE_YEARS = 40;

    // Section / inline heading patterns
    private static final Pattern MANDATORY_HEADING_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—\\s]*)(?:required(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|requirements?|must[\\s-]+have(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|mandatory(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|essential(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|minimum\\s+qualifications?)\\s*(?:[:\\-–—]\\s*(.*)|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PREFERRED_HEADING_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—\\s]*)(?:preferred(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|nice[\\s-]+to[\\s-]+have(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|good[\\s-]+to[\\s-]+have(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|desir(?:ed|able)(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|optional(?:\\s+(?:skills?|requirements?|qualifications?|experience|education|certifications?))?|bonus(?:\\s+(?:skills?|points?|qualifications?|requirements?|certifications?))?|added\\s+advantage|plus(?:\\s+skills?))\\s*(?:[:\\-–—]\\s*(.*)|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NEUTRAL_HEADING_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—\\s]*)(?:education(?:al)?(?:\\s+(?:background|qualifications?))?|certifications?|experience|qualifications?|responsibilities|skills?|about\\s+(?:us|the\\s+role|the\\s+company))\\s*(?:[:\\-–—]\\s*(.*)|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NEGATED_CLAUSE_PATTERN = Pattern.compile(
            "\\b(?:"
            + "no\\s+(?:prior\\s+|previous\\s+|direct\\s+|formal\\s+|hands[- ]on\\s+|specific\\s+)?[^.;\\n]{1,70}?\\b(?:required|needed|necessary|expected|mandatory|experience)"
            + "|not\\s+(?:required|needed|necessary|mandatory|essential|expected|looking\\s+for|seeking)"
            + "|do(?:es)?\\s+not\\s+(?:require|need|expect)"
            + "|don'?t\\s+(?:require|need|expect)"
            + "|without\\s+requiring"
            + "|not\\s+a\\s+requirement"
            + "|none\\s+required"
            + ")\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern INLINE_PREFERRED_PATTERN = Pattern.compile(
            "(?:\\(\\s*(?:preferred|optional|bonus|nice[\\s-]+to[\\s-]+have|good[\\s-]+to[\\s-]+have|plus|desired|desirable)\\s*\\)"
            + "|\\b(?:is|are|would\\s+be)\\s+(?:preferred|optional|a\\s+plus|a\\s+bonus|nice[\\s-]+to[\\s-]+have|good[\\s-]+to[\\s-]+have|desirable|desired|an\\s+added\\s+advantage)\\b"
            + "|\\b(?:nice[\\s-]+to[\\s-]+have|good[\\s-]+to[\\s-]+have|added\\s+advantage|desirable)\\b"
            + "|(?<![A-Za-z])(?:preferred|optional|bonus|desired)\\s*(?:[,.;:!?]|$))",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern INLINE_MANDATORY_PATTERN = Pattern.compile(
            "\\b(?:must\\s+have|must\\s+hold|must\\s+possess|is\\s+required|are\\s+required|required\\s+to\\s+have|mandatory|essential|minimum\\s+(?:of\\s+)?\\d|at\\s+least\\s+\\d)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CONTRAST_SPLIT_PATTERN = Pattern.compile(
            "(?i)(?:,\\s*|\\s+)(?:but|however|although)\\s+"
    );

    // Experience extraction patterns
    private static final Pattern EXP_EXCLUSION_PATTERN = Pattern.compile(
            "\\b(?:founded|established|incorporated|serving|history|in\\s+business|company\\s+has|organization\\s+has|firm\\s+has|warranty|guarantee|bond|agreement|lock[- ]in|contract\\s+(?:duration|period|term)|project\\s+(?:duration|timeline|length)|course\\s+duration|program\\s+duration|degree\\s+duration|bachelor'?s?\\s+program|months?\\s+(?:internship|project|training)|weeks?\\s+(?:internship|project|training)|old|age|retention|archive|validity|valid\\s+for|expiry|expires\\s+in)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXP_DURATION_QUALIFIER_PATTERN = Pattern.compile(
            "^\\s*(?:of\\s+)?(?:degree|program|diploma|course|warranty|bond|contract|lease|term|validity|subscription|license|ago|old|in\\s+business|serving)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXP_RANGE_PATTERN = Pattern.compile(
            "(?i)(?<![\\d.])(\\d{1,2})\\s*(?:[-–—]|to)\\s*(\\d{1,2})\\s*\\+?\\s*(?:years?|yrs?)(?![\\w-])"
    );

    private static final Pattern EXP_MIN_PATTERN = Pattern.compile(
            "(?i)(?:\\b(?:minimum(?:\\s+of)?|at\\s+least)\\s+(\\d{1,2})\\s*\\+?\\s*(?:years?|yrs?)(?![\\w-])"
            + "|(?<![\\d.])(\\d{1,2})\\s*\\+\\s*(?:years?|yrs?)(?![\\w-])"
            + "|(?<![\\d.])(\\d{1,2})\\s*(?:years?|yrs?)\\s+(?:or\\s+more|and\\s+above)(?!\\w))"
    );

    private static final Pattern EXP_EXACT_PATTERN = Pattern.compile(
            "(?i)(?<![\\d.])(\\d{1,2})\\s*(?:years?|yrs?)(?!\\w)"
    );

    private static final Pattern EXP_CONTEXT_PATTERN = Pattern.compile(
            "(?i)\\b(?:experience|exp\\.?|work\\s+history|industry\\s+experience|professional\\s+experience|hands[- ]on|background|years?\\s+in|yrs?\\s+in|relevant\\s+experience|required|preferred|minimum|at\\s+least)\\b"
    );

    private static final Pattern FRESHER_PATTERN = Pattern.compile(
            "(?i)\\b(?:freshers?|entry[\\s-]+level|new\\s+grad(?:uate)?s?|recent\\s+grad(?:uate)?s?)\\b"
    );

    // Education patterns (canonical labels aligned with ResumeSectionParserService)
    private record DegreeRule(Pattern pattern, String canonical) {
    }

    private static final List<DegreeRule> EDUCATION_DEGREE_RULES = List.of(
            new DegreeRule(Pattern.compile("(?<!\\w)(?:Ph\\.?D\\.?|Doctor\\s+of\\s+Philosophy|Doctorate)(?!\\w)", Pattern.CASE_INSENSITIVE), "Ph.D."),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:M\\.?Tech(?:nology)?|Master(?:'s)?\\s+of\\s+Technology)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.Tech"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:M\\.E\\.|M\\.Eng\\.?|Master(?:'s)?\\s+of\\s+Engineering)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.E."),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:M\\.?Sc\\.?|Master(?:'s)?\\s+of\\s+Science)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.Sc"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:M\\.S\\.)(?!\\w)|(?<!\\w)MS(?!\\w)(?!\\s*(?:Office|Word|Excel|PowerPoint|Access|Project|Visio|SQL|Azure))"), "M.S."),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:MBA|M\\.B\\.A\\.?|Master(?:'s)?\\s+of\\s+Business\\s+Administration)(?!\\w)", Pattern.CASE_INSENSITIVE), "MBA"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:MCA|M\\.C\\.A\\.?|Master(?:'s)?\\s+of\\s+Computer\\s+Applications)(?!\\w)", Pattern.CASE_INSENSITIVE), "MCA"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:B\\.?Tech(?:nology)?|Bachelor(?:'s)?\\s+of\\s+Technology)(?!\\w)", Pattern.CASE_INSENSITIVE), "B.Tech"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:B\\.E\\.|B\\.Eng\\.?|Bachelor(?:'s)?\\s+of\\s+Engineering)(?!\\w)|(?<!\\w)BE(?![\\w-])(?=\\s*[,/|–—\\-(]|\\s+(?:in|degree|or|from)\\b|\\s*$)|(?<=[/|]\\s?)BE(?![\\w-])"), "B.E."),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:B\\.?Sc\\.?|Bachelor(?:'s)?\\s+of\\s+Science)(?!\\w)", Pattern.CASE_INSENSITIVE), "B.Sc"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:B\\.S\\.)(?!\\w)"), "B.S."),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:BCA|B\\.C\\.A\\.?|Bachelor(?:'s)?\\s+of\\s+Computer\\s+Applications)(?!\\w)", Pattern.CASE_INSENSITIVE), "BCA"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:BBA|B\\.B\\.A\\.?|Bachelor(?:'s)?\\s+of\\s+Business\\s+Administration)(?!\\w)", Pattern.CASE_INSENSITIVE), "BBA"),
            new DegreeRule(Pattern.compile("(?<!\\w)(?:Diploma|Polytechnic\\s+Diploma|Associate(?:'s)?\\s+Degree)(?!\\w)", Pattern.CASE_INSENSITIVE), "Diploma")
    );

    private static final Pattern RELEVANT_DEGREE_PATTERN = Pattern.compile(
            "(?i)\\b(?:(?:relevant|related|equivalent|engineering|technical|bachelor'?s?|master'?s?|undergraduate|graduate)\\s+degree|degree\\s+in\\s+(?:a\\s+)?(?:relevant|related|computer|it|engineering|science|math|statistics|data)|computer\\s+science\\s+or\\s+(?:related|equivalent)\\s+field)\\b"
    );

    private static final Map<String, Pattern> EDUCATION_FIELD_PATTERNS = buildEducationFieldPatterns();

    private static Map<String, Pattern> buildEducationFieldPatterns() {
        Map<String, Pattern> map = new LinkedHashMap<>();
        map.put("Computer Science", Pattern.compile("(?i)\\b(?:computer\\s+science(?:\\s*(?:&|and)?\\s*engineering)?|cse|cs)\\b"));
        map.put("Information Technology", Pattern.compile("(?i)\\b(?:information\\s+technology|(?-i:IT))\\b"));
        map.put("Software Engineering", Pattern.compile("(?i)\\bsoftware\\s+engineering\\b"));
        map.put("Electronics", Pattern.compile("(?i)\\b(?:electronics(?:\\s*(?:&|and)\\s*communication)?|ece)\\b"));
        map.put("Data Science", Pattern.compile("(?i)\\bdata\\s+science\\b"));
        map.put("Mathematics", Pattern.compile("(?i)\\b(?:applied\\s+)?mathematics\\b"));
        map.put("Statistics", Pattern.compile("(?i)\\b(?:applied\\s+)?statistics\\b"));
        map.put("Engineering", Pattern.compile("(?i)\\bengineering\\b"));
        return map;
    }

    private static final Set<String> COLLEGE_DEGREE_TOKENS = Set.of(
            "Ph.D.", "M.Tech", "M.E.", "M.Sc", "M.S.", "MBA", "MCA", "M.Com", "M.A.",
            "B.Tech", "B.E.", "B.Sc", "B.S.", "BCA", "BBA", "B.Com", "B.A.", "Diploma"
    );

    // Certification patterns
    // Require explicit "Certified" / vendor credential markers so job titles like "AWS Developer" or "Azure Engineer" are never misclassified as certifications.
    private static final Pattern NAMED_VENDOR_CERT_PATTERN = Pattern.compile(
            "(?i)\\b((?:AWS|Amazon\\s+Web\\s+Services|Azure|Microsoft|Google\\s+Cloud|GCP|Oracle|Red\\s+Hat|Kubernetes|Salesforce|Cisco|VMware|HashiCorp|ISTQB|Scrum)\\s+Certified(?::\\s*|\\s+)"
            + "(?:(?!\\b(?:is|are|and|or|to|for|with|preferred|required|optional|mandatory|bonus|experience|skills?|knowledge|certifications?|certificates?|credentials?|equivalent)\\b)[A-Za-z0-9+#-]+(?:\\s+(?!\\b(?:is|are|and|or|to|for|with|preferred|required|optional|mandatory|bonus|experience|skills?|knowledge|certifications?|certificates?|credentials?|equivalent)\\b)[A-Za-z0-9+#-]+){0,5})"
            + "|Google\\s+Cloud\\s+Professional\\s+(?:Cloud\\s+Architect|Data\\s+Engineer|Cloud\\s+Developer|Cloud\\s+DevOps\\s+Engineer|Cloud\\s+Security\\s+Engineer|Machine\\s+Learning\\s+Engineer)"
            + "|CompTIA\\s+(?:Security\\+|Network\\+|A\\+|CySA\\+|PenTest\\+|Cloud\\+))"
    );

    /**
     * Masks recognized vendor certification titles so downstream JD skill extraction does not
     * treat vendor or technology tokens embedded inside certification names (e.g., "AWS" in
     * "AWS Certified Solutions Architect") as standalone skill requirements.
     */
    public static String stripNamedCertificationTitles(String text) {
        if (text == null || text.isBlank()) {
            return text == null ? "" : text;
        }
        return NAMED_VENDOR_CERT_PATTERN.matcher(text).replaceAll(" ");
    }

    private static final Pattern GENERIC_CERT_PHRASE_PATTERN = Pattern.compile(
            "(?i)\\b([A-Za-z0-9+#.]+(?:\\s+[A-Za-z0-9+#.-]+){0,4})\\s+(?:certifications?|certificates?|credentials?|licen[cs]es?)\\b"
    );

    private static final Pattern CERT_ACRONYM_PATTERN = Pattern.compile(
            "(?<!\\w)(CKA|CKAD|CKS|CISSP|CISM|CEH|PMP|PRINCE2|CCNA|CCNP|RHCSA|RHCE|OCP|OCA|SCJP|OCJP|ITIL|TOGAF|PSM|CSM|AZ-900|AZ-104|AZ-204|AZ-305|SAA-C03|CLF-C02|DVA-C02)(?!\\w)"
    );

    private static final Pattern CERT_NON_CERT_PROSE_PATTERN = Pattern.compile(
            "(?i)\\b(?:coursework|online\\s+course|completed\\s+(?:a\\s+)?course|training\\s+(?:in|on|program)|workshop|seminar|webinar|bootcamp|boot\\s+camp|skills?\\s+in|experience\\s+(?:in|with)|knowledge\\s+of|familiarity\\s+with|proficiency\\s+in|degree|diploma|b\\.?tech|m\\.?tech|mca)\\b"
    );

    private static final Pattern CERT_STOP_PREFIX_PATTERN = Pattern.compile(
            "(?i)^(?:any|relevant|related|valid|active|current|professional|industry|recognized|equivalent|preferred|optional|required|mandatory|minimum|a|an|the|such\\s+as|like|including|with|or|and|holding|having|possessing|must\\s+have|preferred\\s+to\\s+have|nice\\s+to\\s+have|good\\s+to\\s+have|bonus|in)\\s+"
    );

    // Resume experience parsing patterns
    private static final Pattern RESUME_EXPLICIT_YEARS_PATTERN = Pattern.compile(
            "(?i)(?<![\\d.])(\\d{1,2}(?:\\.\\d)?)\\s*\\+?\\s*(?:years?|yrs?)\\s+(?:of\\s+)?(?:[A-Za-z-]+\\s+){0,3}experience\\b"
    );

    private static final Pattern RESUME_INTERNSHIP_PATTERN = Pattern.compile(
            "(?i)\\b(?:intern|internship|trainee|apprentice)\\b"
    );

    private static final Pattern RESUME_ROLE_TITLE_PATTERN = Pattern.compile(
            "(?i)\\b(?:engineer|developer|architect|analyst|manager|lead|scientist|consultant|specialist|administrator|programmer|sde|devops|sre)\\b"
    );

    private static final Pattern RESUME_DATE_RANGE_PATTERN = Pattern.compile(
            "(?i)\\b(?:(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+)?(19\\d{2}|20\\d{2})(?:\\s*[-–—]\\s*|\\s+to\\s+)(?:(Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+)?(19\\d{2}|20\\d{2}|Present|Current|Till\\s+Date|Now)\\b"
    );

    // Numeric MM/YYYY - MM/YYYY (or MM/YYYY - Present/Current/Till Date/Now), guarded against DD/MM/YYYY, MM/YYYY/DD, and invalid months.
    private static final Pattern RESUME_NUMERIC_DATE_RANGE_PATTERN = Pattern.compile(
            "(?i)(?<![\\d./-])(0?[1-9]|1[0-2])/(19\\d{2}|20\\d{2})(?![\\d./])(?:\\s*[-–—]\\s*|\\s+to\\s+)(?:(0?[1-9]|1[0-2])/(19\\d{2}|20\\d{2})|(Present|Current|Till\\s+Date|Now))(?![\\d./])"
    );

    private static final Pattern RESUME_FRESHER_CUE_PATTERN = Pattern.compile(
            "(?i)\\b(?:freshers?|entry[\\s-]+level|new\\s+grad(?:uate)?|recent\\s+grad(?:uate)?|pursuing|final\\s+year\\s+student|undergraduate\\s+student)\\b"
    );

    private static final Map<String, Month> MONTH_MAP = buildMonthMap();

    private static Map<String, Month> buildMonthMap() {
        Map<String, Month> map = new LinkedHashMap<>();
        map.put("jan", Month.JANUARY);
        map.put("feb", Month.FEBRUARY);
        map.put("mar", Month.MARCH);
        map.put("apr", Month.APRIL);
        map.put("may", Month.MAY);
        map.put("jun", Month.JUNE);
        map.put("jul", Month.JULY);
        map.put("aug", Month.AUGUST);
        map.put("sep", Month.SEPTEMBER);
        map.put("oct", Month.OCTOBER);
        map.put("nov", Month.NOVEMBER);
        map.put("dec", Month.DECEMBER);
        return map;
    }

    private final ResumeSectionParserService sectionParserService;
    private final Clock clock;

    public JobRequirementIntelligenceService() {
        this(new ResumeSectionParserService(), Clock.systemDefaultZone());
    }

    @Autowired
    public JobRequirementIntelligenceService(ResumeSectionParserService sectionParserService) {
        this(sectionParserService != null ? sectionParserService : new ResumeSectionParserService(), Clock.systemDefaultZone());
    }

    public JobRequirementIntelligenceService(ResumeSectionParserService sectionParserService, Clock clock) {
        this.sectionParserService = sectionParserService != null ? sectionParserService : new ResumeSectionParserService();
        this.clock = clock != null ? clock : Clock.systemDefaultZone();
    }

    public JobRequirementProfile extractRequirements(String jobDescription) {
        if (jobDescription == null || jobDescription.isBlank()) {
            return JobRequirementProfile.empty();
        }

        List<ExperienceRequirement> experienceReqs = new ArrayList<>();
        List<EducationRequirement> educationReqs = new ArrayList<>();
        Map<String, CertificationRequirement> certReqsByKey = new LinkedHashMap<>();
        Set<String> seenExpKeys = new LinkedHashSet<>();
        Set<String> seenEduKeys = new LinkedHashSet<>();

        RequirementLevel sectionLevel = RequirementLevel.UNSPECIFIED;

        for (String rawLine : jobDescription.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }

            for (String segment : splitSentences(line)) {
                String seg = segment.trim();
                if (seg.isEmpty()) {
                    continue;
                }

                for (String part : seg.split(";\\s*")) {
                    String clause = part.trim();
                    if (clause.isEmpty()) {
                        continue;
                    }

                    Matcher prefHeading = PREFERRED_HEADING_PATTERN.matcher(clause);
                    if (prefHeading.matches()) {
                        sectionLevel = RequirementLevel.PREFERRED;
                        String body = prefHeading.group(1);
                        if (body != null && !body.isBlank()) {
                            extractFromClause(body.trim(), sectionLevel, experienceReqs, educationReqs, certReqsByKey, seenExpKeys, seenEduKeys);
                        }
                        continue;
                    }

                    Matcher mandHeading = MANDATORY_HEADING_PATTERN.matcher(clause);
                    if (mandHeading.matches()) {
                        sectionLevel = RequirementLevel.MANDATORY;
                        String body = mandHeading.group(1);
                        if (body != null && !body.isBlank()) {
                            extractFromClause(body.trim(), sectionLevel, experienceReqs, educationReqs, certReqsByKey, seenExpKeys, seenEduKeys);
                        }
                        continue;
                    }

                    Matcher neutralHeading = NEUTRAL_HEADING_PATTERN.matcher(clause);
                    if (neutralHeading.matches()) {
                        sectionLevel = RequirementLevel.UNSPECIFIED;
                        String body = neutralHeading.group(1);
                        if (body != null && !body.isBlank()) {
                            extractFromClause(body.trim(), sectionLevel, experienceReqs, educationReqs, certReqsByKey, seenExpKeys, seenEduKeys);
                        }
                        continue;
                    }

                    extractFromClause(clause, sectionLevel, experienceReqs, educationReqs, certReqsByKey, seenExpKeys, seenEduKeys);
                }
            }
        }

        return new JobRequirementProfile(
                experienceReqs,
                educationReqs,
                new ArrayList<>(certReqsByKey.values()),
                List.of()
        );
    }

    public JobRequirementProfile analyzeAndCompare(String jobDescription, String resumeText) {
        JobRequirementProfile extracted = extractRequirements(jobDescription);
        if (extracted.experienceRequirements().isEmpty()
                && extracted.educationRequirements().isEmpty()
                && extracted.certificationRequirements().isEmpty()) {
            return extracted;
        }

        String text = resumeText != null ? resumeText : "";
        boolean blankResume = text.isBlank();
        Map<String, String> sections = blankResume ? Map.of() : sectionParserService.segmentSections(text);
        List<String> resumeEducation = blankResume ? List.of() : sectionParserService.extractEducation(text);
        List<String> resumeCertifications = blankResume ? List.of() : sectionParserService.extractCertifications(text);
        String rawCertSection = sections.getOrDefault(ResumeSectionParserService.SECTION_CERTIFICATIONS, "");
        ResumeExperienceEvidence expEvidence = blankResume
                ? ResumeExperienceEvidence.empty()
                : extractResumeExperience(text, sections);

        List<RequirementComparisonItem> comparisons = new ArrayList<>();

        for (ExperienceRequirement req : extracted.experienceRequirements()) {
            comparisons.add(compareExperience(req, expEvidence, blankResume));
        }
        for (EducationRequirement req : extracted.educationRequirements()) {
            comparisons.add(compareEducation(req, resumeEducation, blankResume));
        }
        for (CertificationRequirement req : extracted.certificationRequirements()) {
            comparisons.add(compareCertification(req, resumeCertifications, rawCertSection, blankResume));
        }

        return new JobRequirementProfile(
                extracted.experienceRequirements(),
                extracted.educationRequirements(),
                extracted.certificationRequirements(),
                comparisons
        );
    }

    private static final Pattern ABBREVIATION_END_PATTERN = Pattern.compile(
            "(?i)(?:^|[\\s/,(])(?:b\\.e|b\\.eng|b\\.s|b\\.sc|b\\.a|b\\.com|m\\.e|m\\.eng|m\\.s|m\\.sc|m\\.a|m\\.com|ph\\.d|e\\.g|i\\.e|vs|mr|mrs|ms|dr)\\.$"
    );

    private List<String> splitSentences(String line) {
        List<String> result = new ArrayList<>();
        int start = 0;
        int len = line.length();
        for (int i = 0; i < len - 1; i++) {
            char c = line.charAt(i);
            if ((c == '.' || c == '!' || c == '?') && Character.isWhitespace(line.charAt(i + 1))) {
                if (c == '.') {
                    int windowStart = Math.max(start, i - 10);
                    if (ABBREVIATION_END_PATTERN.matcher(line.substring(windowStart, i + 1)).find()) {
                        continue;
                    }
                }
                String segment = line.substring(start, i + 1).trim();
                if (!segment.isEmpty()) {
                    result.add(segment);
                }
                int next = i + 1;
                while (next < len && Character.isWhitespace(line.charAt(next))) {
                    next++;
                }
                start = next;
                i = next - 1;
            }
        }
        if (start < len) {
            String tail = line.substring(start).trim();
            if (!tail.isEmpty()) {
                result.add(tail);
            }
        }
        return result;
    }

    private void extractFromClause(
            String clause,
            RequirementLevel sectionLevel,
            List<ExperienceRequirement> experienceReqs,
            List<EducationRequirement> educationReqs,
            Map<String, CertificationRequirement> certReqsByKey,
            Set<String> seenExpKeys,
            Set<String> seenEduKeys
    ) {
        for (String rawSub : CONTRAST_SPLIT_PATTERN.split(clause)) {
            String sub = rawSub.trim();
            if (sub.isEmpty()) {
                continue;
            }
            RequirementLevel level = classifyClauseLevel(sub, sectionLevel);
            extractExperienceFromClause(sub, level, experienceReqs, seenExpKeys);
            extractEducationFromClause(sub, level, educationReqs, seenEduKeys);
            extractCertificationsFromClause(sub, level, certReqsByKey);
        }
    }

    private RequirementLevel classifyClauseLevel(String clause, RequirementLevel sectionLevel) {
        if (NEGATED_CLAUSE_PATTERN.matcher(clause).find()) {
            return RequirementLevel.NEGATED;
        }
        if (INLINE_PREFERRED_PATTERN.matcher(clause).find()) {
            return RequirementLevel.PREFERRED;
        }
        if (INLINE_MANDATORY_PATTERN.matcher(clause).find()) {
            return RequirementLevel.MANDATORY;
        }
        return sectionLevel;
    }

    private static final Pattern EXP_DOMAIN_AFTER_PATTERN = Pattern.compile(
            "^(?:\\s+(?:of|in|with))?\\s+([A-Za-z][A-Za-z0-9+#./-]*(?:\\s+(?!\\b(?:and|or|with|of|in|to|for|experience|exp\\.?|years?|yrs?|minimum|at\\s+least|required|preferred|optional|bonus|mandatory|essential|hands[- ]on)\\b)[A-Za-z0-9+#./-]+){0,2})",
            Pattern.CASE_INSENSITIVE
    );

    private static final Set<String> EXP_DOMAIN_GENERIC_WORDS = Set.of(
            "experience", "exp", "relevant", "professional", "industry", "work", "total", "overall",
            "prior", "proven", "strong", "solid", "direct", "practical", "commercial", "field",
            "hands-on", "related", "equivalent", "recent", "full-time", "minimum", "years", "year",
            "yrs", "yr", "required", "preferred", "optional", "mandatory", "essential", "development",
            "engineering", "skills", "skill", "knowledge", "background", "expertise", "candidates",
            "and", "or", "with", "in", "of", "for", "to", "a", "an", "the"
    );

    private static final Pattern CERT_LINE_EXPIRED_PATTERN = Pattern.compile(
            "(?i)\\b(?:expired|lapsed|inactive|revoked|retired|not\\s+renewed|validity\\s+ended)\\b"
    );

    private static final Pattern CERT_LINE_NEGATED_PATTERN = Pattern.compile(
            "(?i)\\b(?:not\\s+(?:yet\\s+)?(?:obtained|completed|earned|passed|renewed|active)|not\\s+certified(?:\\s+(?:in|as))?|did\\s+not\\s+pass|do(?:es)?\\s+not\\s+hold|don'?t\\s+hold|never\\s+(?:held|obtained|earned|completed|passed)|failed|no\\s+longer\\s+hold|without)\\b"
    );

    private static final Pattern CERT_LINE_PURSUING_OR_PLANNED_PATTERN = Pattern.compile(
            "(?i)\\b(?:pursuing|currently\\s+pursuing|in[\\s-]+progress|currently\\s+studying|studying\\s+for|preparing\\s+for|working\\s+towards?|enrolled\\s+in|candidate\\s+for|planning\\s+to|plan\\s+to|intend(?:ing)?\\s+to|aiming\\s+to|hoping\\s+to|interested\\s+in|goal\\s+to|would\\s+like\\s+to|will\\s+pursue|will\\s+take|will\\s+obtain|upcoming|ongoing|expected|scheduled|attempting|not\\s+yet\\s+certified)\\b"
    );

    private enum CertEvidenceState {
        OBTAINED,
        PURSUING_OR_PLANNED,
        EXPIRED,
        NEGATED
    }

    private void extractExperienceFromClause(
            String clause,
            RequirementLevel level,
            List<ExperienceRequirement> out,
            Set<String> seenKeys
    ) {
        List<int[]> claimedSpans = new ArrayList<>();
        boolean matchedNumeric = false;
        boolean hasExpContext = EXP_CONTEXT_PATTERN.matcher(clause).find()
                || level == RequirementLevel.MANDATORY
                || level == RequirementLevel.PREFERRED
                || level == RequirementLevel.NEGATED;

        // 1. Ranges like "0-1 years", "3–5 years", "2 to 4 yrs"
        Matcher rangeMatcher = EXP_RANGE_PATTERN.matcher(clause);
        while (rangeMatcher.find()) {
            if (isOverlappingSpan(claimedSpans, rangeMatcher.start(), rangeMatcher.end())
                    || isDisqualifiedAfterMatch(clause, rangeMatcher.end())
                    || isExcludedLocalContext(clause, rangeMatcher.start(), rangeMatcher.end())) {
                continue;
            }
            int min = Integer.parseInt(rangeMatcher.group(1));
            int max = Integer.parseInt(rangeMatcher.group(2));
            if (min > max || max > MAX_REASONABLE_YEARS || !hasExpContext) {
                continue;
            }
            claimedSpans.add(new int[]{rangeMatcher.start(), rangeMatcher.end()});
            String label = min + "-" + max + " years";
            String domain = extractExperienceDomain(clause, rangeMatcher.end());
            addExperience(new ExperienceRequirement(min, max, min == 0, label, domain, level, clause), out, seenKeys);
            matchedNumeric = true;
        }

        // 2. Minimum / open-ended like "2+ years", "Minimum 5 years", "at least 3 years"
        Matcher minMatcher = EXP_MIN_PATTERN.matcher(clause);
        while (minMatcher.find()) {
            if (isOverlappingSpan(claimedSpans, minMatcher.start(), minMatcher.end())
                    || isDisqualifiedAfterMatch(clause, minMatcher.end())
                    || isExcludedLocalContext(clause, minMatcher.start(), minMatcher.end())) {
                continue;
            }
            String numStr = minMatcher.group(1) != null ? minMatcher.group(1)
                    : (minMatcher.group(2) != null ? minMatcher.group(2) : minMatcher.group(3));
            int min = Integer.parseInt(numStr);
            if (min < 0 || min > MAX_REASONABLE_YEARS || !hasExpContext) {
                continue;
            }
            claimedSpans.add(new int[]{minMatcher.start(), minMatcher.end()});
            String label = min + "+ years";
            String domain = extractExperienceDomain(clause, minMatcher.end());
            addExperience(new ExperienceRequirement(min, null, min == 0, label, domain, level, clause), out, seenKeys);
            matchedNumeric = true;
        }

        // 3. Exact years like "2 years of experience"
        Matcher exactMatcher = EXP_EXACT_PATTERN.matcher(clause);
        while (exactMatcher.find()) {
            if (isOverlappingSpan(claimedSpans, exactMatcher.start(), exactMatcher.end())
                    || isDisqualifiedAfterMatch(clause, exactMatcher.end())
                    || isExcludedLocalContext(clause, exactMatcher.start(), exactMatcher.end())) {
                continue;
            }
            int years = Integer.parseInt(exactMatcher.group(1));
            if (years < 0 || years > MAX_REASONABLE_YEARS) {
                continue;
            }
            // Standalone exact years require explicit experience context (not random "3 years" prose)
            boolean explicitExpPhrase = Pattern.compile("(?i)\\b(?:experience|exp\\.?|hands[- ]on)\\b").matcher(clause).find();
            if (!explicitExpPhrase) {
                continue;
            }
            claimedSpans.add(new int[]{exactMatcher.start(), exactMatcher.end()});
            boolean fresher = years == 0;
            String label = fresher ? "Fresher / Entry-level" : years + (years == 1 ? " year" : " years");
            String domain = extractExperienceDomain(clause, exactMatcher.end());
            addExperience(new ExperienceRequirement(years, years, fresher, label, domain, level, clause), out, seenKeys);
            matchedNumeric = true;
        }

        // 4. Fresher / entry-level
        if (FRESHER_PATTERN.matcher(clause).find() && !matchedNumeric) {
            addExperience(new ExperienceRequirement(0, 0, true, "Fresher / Entry-level", null, level, clause), out, seenKeys);
        }
    }

    private boolean isExcludedLocalContext(String clause, int start, int end) {
        int windowStart = Math.max(0, start - 28);
        int windowEnd = Math.min(clause.length(), end + 28);
        return EXP_EXCLUSION_PATTERN.matcher(clause.substring(windowStart, windowEnd)).find();
    }

    private boolean isOverlappingSpan(List<int[]> claimedSpans, int start, int end) {
        for (int[] span : claimedSpans) {
            if (start < span[1] && end > span[0]) {
                return true;
            }
        }
        return false;
    }

    private String extractExperienceDomain(String clause, int matchEnd) {
        if (matchEnd >= clause.length()) {
            return null;
        }
        String tail = clause.substring(matchEnd, Math.min(clause.length(), matchEnd + 48));
        Matcher m = EXP_DOMAIN_AFTER_PATTERN.matcher(tail);
        if (!m.find()) {
            return null;
        }
        String raw = m.group(1).replaceAll("[,.;:!?]+$", "").trim();
        if (raw.isEmpty()) {
            return null;
        }
        String[] tokens = raw.split("\\s+");
        List<String> kept = new ArrayList<>();
        for (String token : tokens) {
            String lower = token.toLowerCase(Locale.ROOT);
            if (!EXP_DOMAIN_GENERIC_WORDS.contains(lower)) {
                kept.add(token);
            }
        }
        if (kept.isEmpty()) {
            return null;
        }
        return String.join(" ", kept);
    }

    private boolean isDisqualifiedAfterMatch(String clause, int matchEnd) {
        if (matchEnd >= clause.length()) {
            return false;
        }
        String tail = clause.substring(matchEnd, Math.min(clause.length(), matchEnd + 32));
        return EXP_DURATION_QUALIFIER_PATTERN.matcher(tail).find();
    }

    private void addExperience(ExperienceRequirement req, List<ExperienceRequirement> out, Set<String> seenKeys) {
        String domainKey = req.domain() != null ? req.domain().toLowerCase(Locale.ROOT) : "";
        String key = req.normalizedLabel().toLowerCase(Locale.ROOT) + "|" + domainKey + "|" + req.level();
        if (seenKeys.add(key)) {
            out.add(req);
        }
    }

    private void extractEducationFromClause(
            String clause,
            RequirementLevel level,
            List<EducationRequirement> out,
            Set<String> seenKeys
    ) {
        List<String> degrees = new ArrayList<>();
        Set<String> degreeSet = new LinkedHashSet<>();
        for (DegreeRule rule : EDUCATION_DEGREE_RULES) {
            if (rule.pattern.matcher(clause).find() && degreeSet.add(rule.canonical)) {
                degrees.add(rule.canonical);
            }
        }

        boolean relevantAccepted = RELEVANT_DEGREE_PATTERN.matcher(clause).find();
        if (degrees.isEmpty() && !relevantAccepted) {
            return;
        }

        List<String> fields = new ArrayList<>();
        for (Map.Entry<String, Pattern> entry : EDUCATION_FIELD_PATTERNS.entrySet()) {
            if (entry.getValue().matcher(clause).find()) {
                fields.add(entry.getKey());
            }
        }

        String label;
        if (!degrees.isEmpty()) {
            label = String.join(" / ", degrees);
        } else {
            label = fields.isEmpty() ? "Relevant degree" : "Relevant degree (" + String.join(", ", fields) + ")";
        }

        String key = label.toLowerCase(Locale.ROOT) + "|" + level + "|" + String.join(",", fields);
        if (seenKeys.add(key)) {
            out.add(new EducationRequirement(degrees, relevantAccepted, fields, label, level, clause));
        }
    }

    private void extractCertificationsFromClause(
            String clause,
            RequirementLevel level,
            Map<String, CertificationRequirement> out
    ) {
        boolean hasCertKeyword = Pattern.compile("(?i)\\b(?:certified|certifications?|certificates?|credentials?|licen[cs]es?)\\b")
                .matcher(clause).find();

        // Filter out ordinary coursework / training / workshops unless explicit vendor certification phrase appears
        Matcher vendorMatcher = NAMED_VENDOR_CERT_PATTERN.matcher(clause);
        boolean foundVendor = false;
        while (vendorMatcher.find()) {
            String raw = cleanCertificationTitle(vendorMatcher.group(1));
            if (!raw.isEmpty()) {
                registerCertification(raw, level, clause, out);
                foundVendor = true;
            }
        }

        // Unambiguous named certification acronyms (e.g., CKA, CISSP, PMP, AZ-104)
        Matcher acronymMatcher = CERT_ACRONYM_PATTERN.matcher(clause);
        while (acronymMatcher.find()) {
            String acronym = acronymMatcher.group(1).trim();
            registerCertification(acronym, level, clause, out);
            foundVendor = true;
        }

        if (!foundVendor && hasCertKeyword && !CERT_NON_CERT_PROSE_PATTERN.matcher(clause).find()) {
            Matcher genericMatcher = GENERIC_CERT_PHRASE_PATTERN.matcher(clause);
            while (genericMatcher.find()) {
                String candidate = cleanCertificationTitle(genericMatcher.group(1));
                if (candidate.isEmpty() || isGenericCertWord(candidate)) {
                    continue;
                }
                registerCertification(candidate + " Certification", level, clause, out);
            }
        }
    }

    private String cleanCertificationTitle(String raw) {
        if (raw == null) {
            return "";
        }
        String cleaned = raw.replaceAll("[,;.!?]+$", "").trim().replaceAll("\\s+", " ");
        boolean stripped;
        do {
            stripped = false;
            Matcher m = CERT_STOP_PREFIX_PATTERN.matcher(cleaned);
            if (m.find()) {
                cleaned = cleaned.substring(m.end()).trim();
                stripped = true;
            }
        } while (stripped && !cleaned.isEmpty());
        return cleaned;
    }

    private boolean isGenericCertWord(String candidate) {
        String lower = candidate.toLowerCase(Locale.ROOT);
        return lower.equals("cloud")
                || lower.equals("technical")
                || lower.equals("professional")
                || lower.equals("relevant")
                || lower.equals("related")
                || lower.equals("industry")
                || lower.equals("valid")
                || lower.equals("active")
                || lower.equals("following")
                || lower.equals("any")
                || lower.equals("preferred")
                || lower.equals("mandatory")
                || lower.equals("required")
                || lower.equals("optional")
                || lower.equals("no")
                || lower.equals("not")
                || lower.equals("none")
                || lower.equals("degree")
                || lower.length() < 2;
    }

    private void registerCertification(
            String displayName,
            RequirementLevel level,
            String sourceClause,
            Map<String, CertificationRequirement> out
    ) {
        String normalizedKey = normalizeCertCanonicalKey(displayName);
        if (normalizedKey.isEmpty()) {
            return;
        }
        CertificationRequirement existing = out.get(normalizedKey);
        if (existing == null || levelPriority(level) > levelPriority(existing.level())) {
            out.put(normalizedKey, new CertificationRequirement(displayName, normalizedKey, level, sourceClause));
        }
    }

    private int levelPriority(RequirementLevel level) {
        return switch (level) {
            case MANDATORY -> 3;
            case PREFERRED -> 2;
            case UNSPECIFIED -> 1;
            case NEGATED -> 0;
        };
    }

    // ==========================================
    // Resume Evidence Extraction & Comparison
    // ==========================================

    // Carefully justified symmetric degree equivalences (never treating unrelated degrees as equivalent)
    private static final Map<String, Set<String>> EQUIVALENT_DEGREES = Map.of(
            "B.Tech", Set.of("B.E."),
            "B.E.", Set.of("B.Tech"),
            "M.Tech", Set.of("M.E."),
            "M.E.", Set.of("M.Tech"),
            "B.S.", Set.of("B.Sc"),
            "B.Sc", Set.of("B.S."),
            "M.S.", Set.of("M.Sc"),
            "M.Sc", Set.of("M.S.")
    );

    // Intrinsically computing/engineering degrees (always treated as related to tech degree requirements)
    private static final Set<String> ALWAYS_RELATED_TECH_DEGREES = Set.of(
            "B.Tech", "B.E.", "BCA", "M.Tech", "M.E.", "MCA"
    );

    // Broad science/doctorate degrees treated as related ONLY when paired with a computing/STEM field in EDUCATION_FIELD_PATTERNS
    private static final Set<String> FIELD_GATED_RELATED_DEGREES = Set.of(
            "B.Sc", "B.S.", "M.Sc", "M.S.", "Ph.D."
    );

    // All technical degrees that trigger related-degree comparison logic when requested
    private static final Set<String> RELATED_TECH_DEGREES = Set.of(
            "B.Tech", "B.E.", "B.Sc", "B.S.", "BCA", "M.Tech", "M.E.", "M.Sc", "M.S.", "MCA", "Ph.D."
    );

    // General non-technology experience domains that may validly compare against overall full-time experience years
    private static final Set<String> GENERAL_EXPERIENCE_DOMAINS = Set.of(
            "software", "backend", "frontend", "full-stack", "fullstack", "web", "mobile",
            "cloud", "data", "devops", "system", "systems", "application", "applications",
            "enterprise", "it", "tech", "technology", "technical", "product", "platform"
    );

    // Normalized certification alias lookup mapping vendor naming variations & exam codes to canonical keys
    private static final Map<String, String> CERT_ALIAS_TO_CANONICAL = buildCertAliasMap();

    private static Map<String, String> buildCertAliasMap() {
        Map<String, String> map = new LinkedHashMap<>();
        registerCertAliases(map, "aws certified solutions architect",
                "aws certified solutions architect", "aws certified solutions architect associate",
                "aws solutions architect associate", "aws saa", "saa c02", "saa c03");
        registerCertAliases(map, "aws certified cloud practitioner",
                "aws certified cloud practitioner", "aws cloud practitioner", "clf c01", "clf c02");
        registerCertAliases(map, "aws certified developer",
                "aws certified developer", "aws certified developer associate",
                "aws developer associate", "dva c02");
        registerCertAliases(map, "az 900 azure fundamentals",
                "az 900", "azure fundamentals", "microsoft certified azure fundamentals",
                "az 900 azure fundamentals");
        registerCertAliases(map, "az 104 azure administrator associate",
                "az 104", "azure administrator associate",
                "microsoft certified azure administrator associate", "az 104 azure administrator associate");
        registerCertAliases(map, "az 204 azure developer associate",
                "az 204", "azure developer associate",
                "microsoft certified azure developer associate", "az 204 azure developer associate");
        registerCertAliases(map, "cka", "cka", "certified kubernetes administrator");
        registerCertAliases(map, "ckad", "ckad", "certified kubernetes application developer");
        registerCertAliases(map, "cks", "cks", "certified kubernetes security specialist");
        registerCertAliases(map, "google cloud professional cloud architect",
                "google cloud professional cloud architect", "gcp pca",
                "google cloud certified professional cloud architect");
        registerCertAliases(map, "pmp", "pmp", "project management professional");
        registerCertAliases(map, "cissp", "cissp", "certified information systems security professional");
        registerCertAliases(map, "rhcsa", "rhcsa", "red hat certified system administrator");
        return map;
    }

    private static void registerCertAliases(Map<String, String> map, String canonical, String... aliases) {
        for (String alias : aliases) {
            map.put(alias, canonical);
        }
    }

    // Domain alias normalization for technology-specific experience matching
    private static final Map<String, String> TECH_DOMAIN_ALIASES = Map.ofEntries(
            Map.entry("postgres", "postgresql"),
            Map.entry("postgre sql", "postgresql"),
            Map.entry("postgresql", "postgresql"),
            Map.entry("js", "javascript"),
            Map.entry("javascript", "javascript"),
            Map.entry("ts", "typescript"),
            Map.entry("typescript", "typescript"),
            Map.entry("k8s", "kubernetes"),
            Map.entry("kubernetes", "kubernetes"),
            Map.entry("google cloud", "gcp"),
            Map.entry("google cloud platform", "gcp"),
            Map.entry("gcp", "gcp"),
            Map.entry("amazon web services", "aws"),
            Map.entry("aws", "aws"),
            Map.entry("microsoft azure", "azure"),
            Map.entry("azure", "azure"),
            Map.entry("spring", "spring boot"),
            Map.entry("spring boot", "spring boot"),
            Map.entry("reactjs", "react"),
            Map.entry("react.js", "react"),
            Map.entry("react", "react"),
            Map.entry("nodejs", "node.js"),
            Map.entry("node.js", "node.js"),
            Map.entry("java", "java"),
            Map.entry("python", "python"),
            Map.entry("sql", "sql"),
            Map.entry("mysql", "mysql"),
            Map.entry("mongodb", "mongodb"),
            Map.entry("docker", "docker"),
            Map.entry("c++", "c++")
    );

    private static final Pattern RESUME_DOMAIN_EXPLICIT_YEARS_PATTERN = Pattern.compile(
            "(?i)(?<![\\d.])(\\d{1,2}(?:\\.\\d)?)\\s*\\+?\\s*(?:years?|yrs?)\\s+(?:of\\s+)?(?:(?:hands[- ]on|relevant|professional|industry)\\s+)?(?:experience\\s+(?:in|with|using)\\s+|(?:in|with)\\s+)?([A-Za-z][A-Za-z0-9+#.]*(?:\\s+(?:Boot|Cloud|Web\\s+Services))?)(?=\\s+(?:experience|exp\\.?|development|engineering|services?|applications?|apps?|systems?|apis?|and|or|with|in)\\b|\\s*(?:[,.;:!?)]|$))"
    );

    private static final Pattern RESUME_TECH_STACK_LINE_PATTERN = Pattern.compile(
            "(?i)^(?:[-*•·▪●■□○∙–—\\s]*)(?:tech(?:\\s+stack)?|technologies|primary\\s+stack|stack)\\s*[:\\-–—]\\s*(.+)$"
    );

    private static final Pattern RESUME_ROLE_HEADER_SPLIT_PATTERN = Pattern.compile(
            "\\s*[|–—]\\s*"
    );

    // Carefully justified symmetric domain mapping for experience matching
    private static String normalizeTechDomain(String rawDomain) {
        if (rawDomain == null || rawDomain.isBlank()) {
            return null;
        }
        String norm = rawDomain.toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
        return TECH_DOMAIN_ALIASES.getOrDefault(norm, norm);
    }

    private static String normalizeCertCanonicalKey(String raw) {
        if (raw == null || raw.isBlank()) {
            return "";
        }
        String norm = raw.toLowerCase(Locale.ROOT)
                .replaceAll("[:\\-–—]+", " ")
                .replaceAll("\\s+(?:certifications?|certificates?|credentials?|licen[cs]es?)$", "")
                .replaceAll("\\s+", " ")
                .trim();
        return CERT_ALIAS_TO_CANONICAL.getOrDefault(norm, norm);
    }

    private record DateInterval(YearMonth start, YearMonth end) {
    }

    private record ResumeExperienceEvidence(
            Double explicitYears,
            Integer computedFullTimeMonths,
            Map<String, Double> explicitDomainYears,
            Map<String, Integer> computedDomainMonths,
            Set<String> mentionedDomainsInExp,
            boolean hasInternshipOnly,
            boolean hasFresherCue,
            List<String> references
    ) {
        static ResumeExperienceEvidence empty() {
            return new ResumeExperienceEvidence(null, null, Map.of(), Map.of(), Set.of(), false, false, List.of());
        }
    }

    private ResumeExperienceEvidence extractResumeExperience(String fullText, Map<String, String> sections) {
        List<String> refs = new ArrayList<>();
        Double explicitYears = null;
        Map<String, Double> explicitDomainYears = new LinkedHashMap<>();

        // Check explicit "X+ years of experience" ONLY in SUMMARY, HEADER, and EXPERIENCE (never EDUCATION/PROJECTS)
        for (String secKey : List.of(
                ResumeSectionParserService.SECTION_SUMMARY,
                ResumeSectionParserService.SECTION_HEADER,
                ResumeSectionParserService.SECTION_EXPERIENCE
        )) {
            String secText = sections.get(secKey);
            if (secText == null || secText.isBlank()) {
                continue;
            }
            for (String rawLine : secText.split("\\r?\\n")) {
                String line = rawLine.trim();
                if (line.isEmpty() || RESUME_INTERNSHIP_PATTERN.matcher(line).find()) {
                    continue;
                }
                Matcher m = RESUME_EXPLICIT_YEARS_PATTERN.matcher(line);
                while (m.find()) {
                    double yrs = Double.parseDouble(m.group(1));
                    if (yrs >= 0 && yrs <= MAX_REASONABLE_YEARS) {
                        if (explicitYears == null || yrs > explicitYears) {
                            explicitYears = yrs;
                            refs.add(m.group().trim());
                        }
                    }
                }
                // Explicit technology-specific claims e.g. "3 years of Java experience", "4+ years experience in Python"
                Matcher dm = RESUME_DOMAIN_EXPLICIT_YEARS_PATTERN.matcher(line);
                while (dm.find()) {
                    double yrs = Double.parseDouble(dm.group(1));
                    String candidateDomain = dm.group(2);
                    if (yrs >= 0 && yrs <= MAX_REASONABLE_YEARS && candidateDomain != null) {
                        String normDomain = normalizeTechDomain(candidateDomain);
                        if (normDomain != null && TECH_DOMAIN_ALIASES.containsValue(normDomain)) {
                            explicitDomainYears.merge(normDomain, yrs, Math::max);
                        }
                    }
                }
            }
        }

        // Parse work-history date intervals strictly from EXPERIENCE section (excluding internship lines).
        // Technology-specific intervals are attributed ONLY from the role's title or explicit Tech Stack line
        // so unrelated technologies mentioned in passing bullets never receive the entire employment duration.
        List<DateInterval> fullTimeIntervals = new ArrayList<>();
        Map<String, List<DateInterval>> domainIntervals = new LinkedHashMap<>();
        Set<String> mentionedDomainsInExp = new LinkedHashSet<>();
        boolean sawInternship = false;

        String expText = sections.get(ResumeSectionParserService.SECTION_EXPERIENCE);
        if (expText != null && !expText.isBlank()) {
            YearMonth now = YearMonth.now(clock);
            String[] lines = expText.split("\\r?\\n");
            boolean currentEntryIsInternship = false;
            DateInterval currentRoleInterval = null;
            Set<String> currentRoleTitleDomains = new LinkedHashSet<>();

            for (String rawLine : lines) {
                String line = rawLine.trim();
                if (line.isEmpty()) {
                    currentEntryIsInternship = false;
                    currentRoleInterval = null;
                    currentRoleTitleDomains = new LinkedHashSet<>();
                    continue;
                }
                if (RESUME_INTERNSHIP_PATTERN.matcher(line).find()) {
                    sawInternship = true;
                    currentEntryIsInternship = true;
                    currentRoleInterval = null;
                    currentRoleTitleDomains = new LinkedHashSet<>();
                    continue;
                }
                boolean isRoleTitleLine = RESUME_ROLE_TITLE_PATTERN.matcher(line).find()
                        && !line.startsWith("-") && !line.startsWith("•") && !line.startsWith("*");
                if (isRoleTitleLine) {
                    currentEntryIsInternship = false;
                    currentRoleInterval = null;
                    currentRoleTitleDomains = extractKnownTechDomains(line);
                }

                // Track any known tech domain mentioned in non-internship lines (for INSUFFICIENT_EVIDENCE messaging)
                if (!currentEntryIsInternship) {
                    mentionedDomainsInExp.addAll(extractKnownTechDomains(line));
                }

                // Match numeric MM/YYYY ranges first so suffixes like "2022 - Present" in "06/2022 - Present"
                // do not double-count or override the explicit start month.
                List<int[]> numericDateSpans = new ArrayList<>();
                Matcher numDm = RESUME_NUMERIC_DATE_RANGE_PATTERN.matcher(line);
                while (numDm.find()) {
                    numericDateSpans.add(new int[]{numDm.start(), numDm.end()});
                    if (currentEntryIsInternship) {
                        sawInternship = true;
                        continue;
                    }
                    DateInterval interval = parseNumericDateInterval(numDm, now);
                    if (interval != null) {
                        fullTimeIntervals.add(interval);
                        currentRoleInterval = interval;
                        Set<String> headerDomains = extractKnownTechDomains(RESUME_ROLE_HEADER_SPLIT_PATTERN.split(line)[0]);
                        headerDomains.addAll(currentRoleTitleDomains);
                        for (String dom : headerDomains) {
                            domainIntervals.computeIfAbsent(dom, k -> new ArrayList<>()).add(interval);
                        }
                    }
                }

                Matcher dm = RESUME_DATE_RANGE_PATTERN.matcher(line);
                while (dm.find()) {
                    if (overlapsAnySpan(dm.start(), dm.end(), numericDateSpans)) {
                        continue;
                    }
                    if (currentEntryIsInternship) {
                        sawInternship = true;
                        continue;
                    }
                    DateInterval interval = parseDateInterval(dm, now);
                    if (interval != null) {
                        fullTimeIntervals.add(interval);
                        currentRoleInterval = interval;
                        // Attribute interval to domains explicitly named in the role title/header line
                        Set<String> headerDomains = extractKnownTechDomains(RESUME_ROLE_HEADER_SPLIT_PATTERN.split(line)[0]);
                        headerDomains.addAll(currentRoleTitleDomains);
                        for (String dom : headerDomains) {
                            domainIntervals.computeIfAbsent(dom, k -> new ArrayList<>()).add(interval);
                        }
                    }
                }

                // Dedicated role "Tech Stack: ..." line associates those technologies with the current role interval
                if (!currentEntryIsInternship && currentRoleInterval != null) {
                    Matcher stackMatcher = RESUME_TECH_STACK_LINE_PATTERN.matcher(line);
                    if (stackMatcher.matches()) {
                        for (String dom : extractKnownTechDomains(stackMatcher.group(1))) {
                            domainIntervals.computeIfAbsent(dom, k -> new ArrayList<>()).add(currentRoleInterval);
                        }
                    }
                }
            }
        }

        Integer computedMonths = computeMergedMonths(fullTimeIntervals);
        if (computedMonths != null && computedMonths > 0) {
            refs.add(String.format(Locale.ROOT, "%.1f years full-time history", computedMonths / 12.0));
        }

        Map<String, Integer> computedDomainMonths = new LinkedHashMap<>();
        for (Map.Entry<String, List<DateInterval>> entry : domainIntervals.entrySet()) {
            Integer months = computeMergedMonths(entry.getValue());
            if (months != null && months > 0) {
                computedDomainMonths.put(entry.getKey(), months);
            }
        }

        boolean hasFresherCue = RESUME_FRESHER_CUE_PATTERN.matcher(fullText).find();
        return new ResumeExperienceEvidence(
                explicitYears,
                computedMonths,
                explicitDomainYears,
                computedDomainMonths,
                mentionedDomainsInExp,
                sawInternship && computedMonths == null && explicitYears == null,
                hasFresherCue,
                refs
        );
    }

    private Integer computeMergedMonths(List<DateInterval> intervals) {
        if (intervals == null || intervals.isEmpty()) {
            return null;
        }
        List<DateInterval> merged = mergeIntervals(intervals);
        int totalMonths = 0;
        for (DateInterval iv : merged) {
            int months = (iv.end.getYear() - iv.start.getYear()) * 12
                    + (iv.end.getMonthValue() - iv.start.getMonthValue()) + 1;
            if (months > 0) {
                totalMonths += months;
            }
        }
        return totalMonths > 0 ? totalMonths : null;
    }

    private Set<String> extractKnownTechDomains(String text) {
        Set<String> found = new LinkedHashSet<>();
        if (text == null || text.isBlank()) {
            return found;
        }
        for (Map.Entry<String, String> entry : TECH_DOMAIN_ALIASES.entrySet()) {
            String alias = entry.getKey();
            // Skip short/ambiguous "spring" when checking titles unless paired with "boot"
            if ("spring".equals(alias)) {
                continue;
            }
            if (Pattern.compile("(?<!\\w)" + Pattern.quote(alias) + "(?!\\w)", Pattern.CASE_INSENSITIVE)
                    .matcher(text)
                    .find()) {
                // Guard bare "java" against "javascript"
                if ("java".equals(alias) && !Pattern.compile("(?<!\\w)java(?!\\w)(?!(?i)[\\s/-]+script\\b)", Pattern.CASE_INSENSITIVE).matcher(text).find()) {
                    continue;
                }
                found.add(entry.getValue());
            }
        }
        return found;
    }

    private DateInterval parseDateInterval(Matcher dm, YearMonth now) {
        String startMonthStr = dm.group(1);
        int startYear = Integer.parseInt(dm.group(2));
        String endMonthStr = dm.group(3);
        String endToken = dm.group(4);

        Month startMonth = startMonthStr != null ? parseMonth(startMonthStr) : Month.JANUARY;
        YearMonth start = YearMonth.of(startYear, startMonth);
        YearMonth end;
        if (endToken.matches("(?i)present|current|till\\s+date|now")) {
            end = now;
        } else {
            int endYear = Integer.parseInt(endToken);
            Month endMonth = endMonthStr != null ? parseMonth(endMonthStr) : Month.DECEMBER;
            end = YearMonth.of(endYear, endMonth);
        }
        if (end.isBefore(start) || start.isAfter(now)) {
            return null;
        }
        if (end.isAfter(now)) {
            end = now;
        }
        return new DateInterval(start, end);
    }

    private DateInterval parseNumericDateInterval(Matcher dm, YearMonth now) {
        int startMonth = Integer.parseInt(dm.group(1));
        int startYear = Integer.parseInt(dm.group(2));
        YearMonth start = YearMonth.of(startYear, startMonth);
        YearMonth end;
        if (dm.group(5) != null) {
            end = now;
        } else {
            int endMonth = Integer.parseInt(dm.group(3));
            int endYear = Integer.parseInt(dm.group(4));
            end = YearMonth.of(endYear, endMonth);
        }
        if (end.isBefore(start) || start.isAfter(now)) {
            return null;
        }
        if (end.isAfter(now)) {
            end = now;
        }
        return new DateInterval(start, end);
    }

    private static boolean overlapsAnySpan(int start, int end, List<int[]> spans) {
        for (int[] span : spans) {
            if (start < span[1] && end > span[0]) {
                return true;
            }
        }
        return false;
    }

    private Month parseMonth(String token) {
        String key = token.substring(0, Math.min(3, token.length())).toLowerCase(Locale.ROOT);
        return MONTH_MAP.getOrDefault(key, Month.JANUARY);
    }

    private List<DateInterval> mergeIntervals(List<DateInterval> intervals) {
        List<DateInterval> sorted = new ArrayList<>(intervals);
        sorted.sort(Comparator.comparing(DateInterval::start).thenComparing(DateInterval::end));
        List<DateInterval> merged = new ArrayList<>();
        DateInterval current = sorted.get(0);
        for (int i = 1; i < sorted.size(); i++) {
            DateInterval next = sorted.get(i);
            if (!next.start.isAfter(current.end.plusMonths(1))) {
                YearMonth newEnd = next.end.isAfter(current.end) ? next.end : current.end;
                current = new DateInterval(current.start, newEnd);
            } else {
                merged.add(current);
                current = next;
            }
        }
        merged.add(current);
        return merged;
    }

    private RequirementComparisonItem compareExperience(
            ExperienceRequirement req,
            ResumeExperienceEvidence evidence,
            boolean blankResume
    ) {
        String label = req.domain() != null
                ? req.normalizedLabel() + " (" + req.domain() + ")"
                : req.normalizedLabel();
        if (req.level() == RequirementLevel.NEGATED) {
            return new RequirementComparisonItem(
                    RequirementCategory.EXPERIENCE,
                    label,
                    req.level(),
                    RequirementMatchStatus.SATISFIED,
                    "Explicitly not required by the job description.",
                    List.of()
            );
        }
        if (blankResume) {
            return new RequirementComparisonItem(
                    RequirementCategory.EXPERIENCE,
                    label,
                    req.level(),
                    RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                    "Resume text is empty; experience requirement could not be verified.",
                    List.of()
            );
        }

        // Domain-specific experience comparison: NEVER fall back to overall career duration for specific technologies
        // (known aliases OR unmapped technologies like Rust, Kafka, Go, Terraform).
        if (req.domain() != null && !req.fresher()) {
            String normDomain = normalizeTechDomain(req.domain());
            boolean isGeneralDomain = normDomain != null && GENERAL_EXPERIENCE_DOMAINS.contains(normDomain);
            if (!isGeneralDomain) {
                if (normDomain != null && TECH_DOMAIN_ALIASES.containsValue(normDomain)) {
                    Double domExplicit = evidence.explicitDomainYears.get(normDomain);
                    Integer domMonths = evidence.computedDomainMonths.get(normDomain);
                    Double verifiedDomainYears = null;
                    List<String> domRefs = new ArrayList<>();
                    if (domExplicit != null) {
                        verifiedDomainYears = domExplicit;
                        domRefs.add(String.format(Locale.ROOT, "%.1f years explicit %s experience", domExplicit, req.domain()));
                    }
                    if (domMonths != null) {
                        double fromHistory = domMonths / 12.0;
                        if (verifiedDomainYears == null || fromHistory > verifiedDomainYears) {
                            verifiedDomainYears = fromHistory;
                        }
                        domRefs.add(String.format(Locale.ROOT, "%.1f years %s role history", fromHistory, req.domain()));
                    }
                    if (verifiedDomainYears == null) {
                        String msg = evidence.mentionedDomainsInExp.contains(normDomain)
                                ? "Resume mentions " + req.domain() + " in experience, but duration specifically using " + req.domain() + " could not be verified."
                                : "No verified duration specifically in " + req.domain() + " was found in the resume.";
                        return new RequirementComparisonItem(
                                RequirementCategory.EXPERIENCE,
                                label,
                                req.level(),
                                RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                                msg,
                                List.of()
                        );
                    }
                    int minReq = req.minYears() != null ? req.minYears() : 0;
                    if (verifiedDomainYears + 0.05 >= minReq) {
                        return new RequirementComparisonItem(
                                RequirementCategory.EXPERIENCE,
                                label,
                                req.level(),
                                RequirementMatchStatus.SATISFIED,
                                "Verified " + req.domain() + " experience meets the minimum requirement.",
                                domRefs
                        );
                    }
                    return new RequirementComparisonItem(
                            RequirementCategory.EXPERIENCE,
                            label,
                            req.level(),
                            RequirementMatchStatus.MISSING,
                            "Verified " + req.domain() + " experience is below the required minimum.",
                            domRefs
                    );
                }
                return new RequirementComparisonItem(
                        RequirementCategory.EXPERIENCE,
                        label,
                        req.level(),
                        RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                        "No verified duration specifically in " + req.domain() + " was found in the resume.",
                        List.of()
                );
            }
        }

        Double verifiedYears = null;
        if (evidence.explicitYears != null && evidence.computedFullTimeMonths != null) {
            verifiedYears = Math.max(evidence.explicitYears, evidence.computedFullTimeMonths / 12.0);
        } else if (evidence.explicitYears != null) {
            verifiedYears = evidence.explicitYears;
        } else if (evidence.computedFullTimeMonths != null) {
            verifiedYears = evidence.computedFullTimeMonths / 12.0;
        }

        if (req.fresher()) {
            if (verifiedYears != null && req.maxYears() != null && verifiedYears > req.maxYears() + 0.5) {
                return new RequirementComparisonItem(
                        RequirementCategory.EXPERIENCE,
                        label,
                        req.level(),
                        RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                        "Resume indicates more full-time experience than the specified entry-level range.",
                        evidence.references
                );
            }
            if (evidence.hasFresherCue || evidence.hasInternshipOnly || (verifiedYears != null && verifiedYears <= (req.maxYears() != null ? req.maxYears() + 0.5 : 1.0))) {
                return new RequirementComparisonItem(
                        RequirementCategory.EXPERIENCE,
                        label,
                        req.level(),
                        RequirementMatchStatus.SATISFIED,
                        "Entry-level / fresher requirement is supported by the resume.",
                        evidence.references
                );
            }
            return new RequirementComparisonItem(
                    RequirementCategory.EXPERIENCE,
                    label,
                    req.level(),
                    RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                    "No explicit experience timeline or fresher indicator was found in the resume.",
                    List.of()
            );
        }

        if (verifiedYears == null) {
            String message = evidence.hasInternshipOnly
                    ? "Internship experience found, but full-time professional experience duration could not be verified."
                    : "No explicit full-time professional experience duration was found in the resume.";
            return new RequirementComparisonItem(
                    RequirementCategory.EXPERIENCE,
                    label,
                    req.level(),
                    RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                    message,
                    List.of()
            );
        }

        int minReq = req.minYears() != null ? req.minYears() : 0;
        if (verifiedYears + 0.05 >= minReq) {
            String note = (req.maxYears() != null && verifiedYears > req.maxYears() + 0.5)
                    ? "Resume exceeds the upper end of the stated experience range."
                    : "Resume meets the minimum experience requirement.";
            return new RequirementComparisonItem(
                    RequirementCategory.EXPERIENCE,
                    label,
                    req.level(),
                    RequirementMatchStatus.SATISFIED,
                    note,
                    evidence.references
            );
        }

        return new RequirementComparisonItem(
                RequirementCategory.EXPERIENCE,
                label,
                req.level(),
                RequirementMatchStatus.MISSING,
                "Verified full-time experience in the resume is below the required minimum.",
                evidence.references
        );
    }

    private RequirementComparisonItem compareEducation(
            EducationRequirement req,
            List<String> resumeEducation,
            boolean blankResume
    ) {
        if (req.level() == RequirementLevel.NEGATED) {
            return new RequirementComparisonItem(
                    RequirementCategory.EDUCATION,
                    req.normalizedLabel(),
                    req.level(),
                    RequirementMatchStatus.SATISFIED,
                    "Explicitly not required by the job description.",
                    List.of()
            );
        }
        if (blankResume || resumeEducation == null || resumeEducation.isEmpty()) {
            return new RequirementComparisonItem(
                    RequirementCategory.EDUCATION,
                    req.normalizedLabel(),
                    req.level(),
                    RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                    "No education qualification was found in the resume to verify this requirement.",
                    List.of()
            );
        }

        if (!req.acceptedDegrees().isEmpty()) {
            // 1. Exact canonical degree match
            for (String degree : req.acceptedDegrees()) {
                for (String eduRecord : resumeEducation) {
                    if (containsExactDegree(eduRecord, degree)) {
                        return new RequirementComparisonItem(
                                RequirementCategory.EDUCATION,
                                req.normalizedLabel(),
                                req.level(),
                                RequirementMatchStatus.SATISFIED,
                                "Matching education qualification found in the resume.",
                                List.of(degree)
                        );
                    }
                }
            }
            // 2. Carefully justified degree equivalence (e.g., B.E. <-> B.Tech, M.E. <-> M.Tech, B.S. <-> B.Sc)
            for (String requested : req.acceptedDegrees()) {
                Set<String> equivalents = EQUIVALENT_DEGREES.getOrDefault(requested, Set.of());
                for (String eq : equivalents) {
                    for (String eduRecord : resumeEducation) {
                        if (containsExactDegree(eduRecord, eq)) {
                            return new RequirementComparisonItem(
                                    RequirementCategory.EDUCATION,
                                    req.normalizedLabel(),
                                    req.level(),
                                    RequirementMatchStatus.SATISFIED,
                                    "Equivalent qualification (" + eq + ") found for requested degree (" + requested + ").",
                                    List.of(eq)
                            );
                        }
                    }
                }
            }
            // 3. Distinct related technical degree (do NOT mark SATISFIED or pretend unrelated).
            // Broad science/doctorate degrees (B.Sc, B.S., M.Sc, M.S., Ph.D.) qualify as related ONLY with a computing/STEM field.
            boolean requestedIsTech = req.acceptedDegrees().stream().anyMatch(RELATED_TECH_DEGREES::contains);
            if (requestedIsTech) {
                for (String eduRecord : resumeEducation) {
                    for (String related : RELATED_TECH_DEGREES) {
                        if (!containsExactDegree(eduRecord, related)) {
                            continue;
                        }
                        if (ALWAYS_RELATED_TECH_DEGREES.contains(related)
                                || (FIELD_GATED_RELATED_DEGREES.contains(related) && hasAnyTechnicalField(eduRecord))) {
                            return new RequirementComparisonItem(
                                    RequirementCategory.EDUCATION,
                                    req.normalizedLabel(),
                                    req.level(),
                                    RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                                    "A related degree (" + related + ") was found, but it is not directly equivalent to the requested qualification.",
                                    List.of(related)
                            );
                        }
                    }
                }
            }
            return new RequirementComparisonItem(
                    RequirementCategory.EDUCATION,
                    req.normalizedLabel(),
                    req.level(),
                    RequirementMatchStatus.MISSING,
                    "None of the requested degree qualifications were found in the resume.",
                    List.of()
            );
        }

        // Relevant degree requirement without specific degree list
        boolean hasCollegeDegree = false;
        String matchedCollegeDegree = null;
        boolean matchesField = false;
        for (String eduRecord : resumeEducation) {
            for (String collegeDegree : COLLEGE_DEGREE_TOKENS) {
                if (containsExactDegree(eduRecord, collegeDegree)) {
                    hasCollegeDegree = true;
                    matchedCollegeDegree = collegeDegree;
                    if (!req.preferredFields().isEmpty()) {
                        for (String field : req.preferredFields()) {
                            Pattern fp = EDUCATION_FIELD_PATTERNS.get(field);
                            if (fp != null && fp.matcher(eduRecord).find()) {
                                matchesField = true;
                            }
                        }
                    }
                }
            }
        }
        if (!hasCollegeDegree) {
            return new RequirementComparisonItem(
                    RequirementCategory.EDUCATION,
                    req.normalizedLabel(),
                    req.level(),
                    RequirementMatchStatus.MISSING,
                    "No university/college degree was found in the resume.",
                    List.of()
            );
        }
        if (req.preferredFields().isEmpty() || matchesField) {
            return new RequirementComparisonItem(
                    RequirementCategory.EDUCATION,
                    req.normalizedLabel(),
                    req.level(),
                    RequirementMatchStatus.SATISFIED,
                    "A relevant degree qualification was found in the resume.",
                    List.of(matchedCollegeDegree)
            );
        }
        return new RequirementComparisonItem(
                RequirementCategory.EDUCATION,
                req.normalizedLabel(),
                req.level(),
                RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                "A college degree was found, but relevance to the stated field could not be confirmed.",
                List.of(matchedCollegeDegree)
        );
    }

    private boolean hasAnyTechnicalField(String eduRecord) {
        if (eduRecord == null || eduRecord.isBlank()) {
            return false;
        }
        for (Pattern fieldPattern : EDUCATION_FIELD_PATTERNS.values()) {
            if (fieldPattern.matcher(eduRecord).find()) {
                return true;
            }
        }
        return false;
    }

    private boolean containsExactDegree(String eduRecord, String degree) {
        return Pattern.compile("(?<!\\w)" + Pattern.quote(degree) + "(?!\\w)", Pattern.CASE_INSENSITIVE)
                .matcher(eduRecord)
                .find();
    }

    private RequirementComparisonItem compareCertification(
            CertificationRequirement req,
            List<String> resumeCertifications,
            String rawCertSection,
            boolean blankResume
    ) {
        if (req.level() == RequirementLevel.NEGATED) {
            return new RequirementComparisonItem(
                    RequirementCategory.CERTIFICATION,
                    req.certificationName(),
                    req.level(),
                    RequirementMatchStatus.SATISFIED,
                    "Explicitly not required by the job description.",
                    List.of()
            );
        }
        if (blankResume) {
            return new RequirementComparisonItem(
                    RequirementCategory.CERTIFICATION,
                    req.certificationName(),
                    req.level(),
                    RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                    "Resume text is empty; certification requirement could not be verified.",
                    List.of()
            );
        }

        String normReqKey = req.normalizedKey();
        CertEvidenceState bestRawState = null;

        // Inspect CERTIFICATIONS section line-by-line (including known aliases) so planned, pursuing, negated, or expired lines never falsely pass
        if (rawCertSection != null && !rawCertSection.isBlank()) {
            for (String rawLine : rawCertSection.split("\\r?\\n")) {
                String line = rawLine.trim();
                if (line.isEmpty() || !lineMatchesCertCanonical(line, normReqKey)) {
                    continue;
                }
                CertEvidenceState lineState = classifyCertLineState(line);
                if (lineState == CertEvidenceState.OBTAINED) {
                    return new RequirementComparisonItem(
                            RequirementCategory.CERTIFICATION,
                            req.certificationName(),
                            req.level(),
                            RequirementMatchStatus.SATISFIED,
                            "Matching obtained certification found in the resume's certifications section.",
                            List.of(req.certificationName())
                    );
                }
                if (bestRawState == null || certStatePriority(lineState) > certStatePriority(bestRawState)) {
                    bestRawState = lineState;
                }
            }
        }

        if (bestRawState != null) {
            return buildNonObtainedCertComparison(req, bestRawState);
        }

        // Exact canonical match in ResumeSectionParserService.extractCertifications()
        for (String cert : resumeCertifications) {
            String normCert = cert.toLowerCase(Locale.ROOT).trim();
            if (normCert.equals(normReqKey) || normReqKey.equals(normCert + " certification")) {
                CertEvidenceState canonicalState = resolveCanonicalCertState(rawCertSection, normCert);
                if (canonicalState == CertEvidenceState.OBTAINED) {
                    return new RequirementComparisonItem(
                            RequirementCategory.CERTIFICATION,
                            req.certificationName(),
                            req.level(),
                            RequirementMatchStatus.SATISFIED,
                            "Matching obtained certification found in the resume.",
                            List.of(cert)
                    );
                }
                return buildNonObtainedCertComparison(req, canonicalState);
            }
            // Partial vendor match (e.g., resume lists "AWS", JD requires "AWS Certified Solutions Architect")
            if (normReqKey.startsWith(normCert + " ") || (normCert.length() >= 3 && normReqKey.contains(normCert))) {
                return new RequirementComparisonItem(
                        RequirementCategory.CERTIFICATION,
                        req.certificationName(),
                        req.level(),
                        RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                        "A related credential was found, but the exact requested certification title could not be confirmed.",
                        List.of(cert)
                );
            }
        }

        return new RequirementComparisonItem(
                RequirementCategory.CERTIFICATION,
                req.certificationName(),
                req.level(),
                RequirementMatchStatus.MISSING,
                "Requested certification was not found in the resume's certifications section.",
                List.of()
        );
    }

    private CertEvidenceState classifyCertLineState(String line) {
        if (CERT_LINE_EXPIRED_PATTERN.matcher(line).find()) {
            return CertEvidenceState.EXPIRED;
        }
        if (CERT_LINE_NEGATED_PATTERN.matcher(line).find()) {
            return CertEvidenceState.NEGATED;
        }
        if (CERT_LINE_PURSUING_OR_PLANNED_PATTERN.matcher(line).find()) {
            return CertEvidenceState.PURSUING_OR_PLANNED;
        }
        return CertEvidenceState.OBTAINED;
    }

    private CertEvidenceState resolveCanonicalCertState(String rawCertSection, String normCert) {
        if (rawCertSection == null || rawCertSection.isBlank()) {
            return CertEvidenceState.OBTAINED;
        }
        boolean sawMatch = false;
        CertEvidenceState best = null;
        for (String rawLine : rawCertSection.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || !containsNormalizedToken(line, normCert)) {
                continue;
            }
            sawMatch = true;
            CertEvidenceState state = classifyCertLineState(line);
            if (state == CertEvidenceState.OBTAINED) {
                return CertEvidenceState.OBTAINED;
            }
            if (best == null || certStatePriority(state) > certStatePriority(best)) {
                best = state;
            }
        }
        return sawMatch ? best : CertEvidenceState.OBTAINED;
    }

    private int certStatePriority(CertEvidenceState state) {
        return switch (state) {
            case OBTAINED -> 4;
            case PURSUING_OR_PLANNED -> 3;
            case EXPIRED -> 2;
            case NEGATED -> 1;
        };
    }

    private RequirementComparisonItem buildNonObtainedCertComparison(CertificationRequirement req, CertEvidenceState state) {
        return switch (state) {
            case PURSUING_OR_PLANNED -> new RequirementComparisonItem(
                    RequirementCategory.CERTIFICATION,
                    req.certificationName(),
                    req.level(),
                    RequirementMatchStatus.INSUFFICIENT_EVIDENCE,
                    "Certification is listed as planned, intended, or currently being pursued rather than obtained.",
                    List.of()
            );
            case EXPIRED -> new RequirementComparisonItem(
                    RequirementCategory.CERTIFICATION,
                    req.certificationName(),
                    req.level(),
                    RequirementMatchStatus.MISSING,
                    "Certification is explicitly listed as expired or inactive in the resume.",
                    List.of()
            );
            case NEGATED -> new RequirementComparisonItem(
                    RequirementCategory.CERTIFICATION,
                    req.certificationName(),
                    req.level(),
                    RequirementMatchStatus.MISSING,
                    "Resume explicitly indicates this certification has not been obtained.",
                    List.of()
            );
            case OBTAINED -> new RequirementComparisonItem(
                    RequirementCategory.CERTIFICATION,
                    req.certificationName(),
                    req.level(),
                    RequirementMatchStatus.SATISFIED,
                    "Matching obtained certification found in the resume.",
                    List.of(req.certificationName())
            );
        };
    }

    private boolean lineMatchesCertCanonical(String line, String normReqKey) {
        if (containsNormalizedToken(line, normReqKey)) {
            return true;
        }
        String normLine = line.toLowerCase(Locale.ROOT).replaceAll("[:\\-–—]+", " ").replaceAll("\\s+", " ");
        for (Map.Entry<String, String> entry : CERT_ALIAS_TO_CANONICAL.entrySet()) {
            if (entry.getValue().equals(normReqKey)
                    && Pattern.compile("(?<!\\w)" + Pattern.quote(entry.getKey()) + "(?!\\w)").matcher(normLine).find()) {
                return true;
            }
        }
        return false;
    }

    private boolean containsNormalizedToken(String haystack, String needle) {
        return Pattern.compile("(?<!\\w)" + Pattern.quote(needle) + "(?!\\w)", Pattern.CASE_INSENSITIVE)
                .matcher(haystack.replaceAll("[:\\-–—]+", " ").replaceAll("\\s+", " "))
                .find();
    }
}
