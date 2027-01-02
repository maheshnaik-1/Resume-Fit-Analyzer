package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.AliasScope;
import com.resumeanalyzer.catalog.SkillAliasRule;
import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.dto.SkillAnalysisResultDto;
import com.resumeanalyzer.service.evidence.EvidenceTier;
import com.resumeanalyzer.service.evidence.SkillEvidenceLedger;
import com.resumeanalyzer.service.evidence.SkillEvidenceRecord;
import com.resumeanalyzer.service.requirements.JobRequirementIntelligenceService;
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

    // Precompiled regex patterns for job description skill detection (AliasScope.BOTH_JD_AND_RESUME)
    private static final Map<String, List<Pattern>> JOB_PATTERNS = new LinkedHashMap<>();

    // Parallel rule metadata for JOB_PATTERNS entries requiring guard checks
    private static final Map<String, List<SkillAliasRule>> JOB_PATTERN_RULES = new LinkedHashMap<>();

    private static final Pattern INTEREST_HOBBY_LINE_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:(?:other|personal|areas?\\s+of)?\\s*interests?(?:\\s*(?:&|and|/)\\s*hobb(?:y|ies))?|hobb(?:y|ies)|leisure|activities)\\s*[:\\-–—]",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern UNRELATED_SECTION_HEADING_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●#\\s]*)(?:references?|interests?(?:\\s*(?:&|and|/)\\s*hobb(?:y|ies))?|hobb(?:y|ies)|leisure(?:\\s+activities)?)\\s*:?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CONTACT_LINE_PATTERN = Pattern.compile(
            "(?i)^(?:address|contact(?:\\s+no)?|phone|tel|mobile|mail(?:\\s+id)?|email|linkedin|github|portfolio|website)\\s*[:\\-–—].*"
    );

    // Dot-preserving clause character: keeps internal dots (Node.js, React.js, v2.0, U.S.)
    // while terminating cleanly at sentence-ending ". ", EOL/EOF ".", ";", and newlines.
    // Strictly disjoint alternatives keep matching linear (no catastrophic backtracking).
    private static final String CLAUSE_CHAR =
            "(?:[^.;\\n\\r]|\\.(?=[^\\s.;\\n\\r]))";

    private static final String INCIDENTAL_CLAUSE_STOP =
            "(?!,\\s*(?:(?:and|but|while|however|whereas|yet|although|though)\\s+)?(?:i\\s+)?(?:have\\s+)?(?:built|building|developed|developing|implemented|implementing|created|creating|maintained|maintaining|managed|managing|optimized|designed|engineered|deployed|configured|integrated|used|using|worked\\s+on|worked\\s+with|working\\s+(?:on|with)|proficient|experienced|skilled|specialized|expertise|strong|expert|hands[- ]on)\\b"
            + "|\\s+(?:and|but|while|however|whereas|yet|although|though)\\s+(?:i\\s+)?(?:have\\s+)?(?:built|building|developed|developing|implemented|implementing|created|creating|maintained|maintaining|managed|managing|optimized|designed|engineered|deployed|configured|integrated|used|using|worked\\s+on|worked\\s+with|working\\s+(?:on|with)|proficient|experienced|skilled|specialized|expertise|strong|expert|hands[- ]on)\\b)" + CLAUSE_CHAR;

    private static final Pattern INCIDENTAL_MENTION_PATTERN = Pattern.compile(
            "\\b(?:interested\\s+in\\s+(?:learning|exploring|working\\s+with)|interest(?:ed)?\\s+in\\s+learning"
            + "|(?:currently|actively|presently|now|still)\\s+(?:learning|exploring)"
            + "|(?:planning|hoping|aiming|eager|keen|want(?:s|ed|ing)?|looking\\s+(?:forward\\s+)?|aspire|willing)\\s+to\\s+learn(?:ing)?"
            + "|passionate\\s+about|curious\\s+about|hobbies?\\s+include(?:s|d)?)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:attended|participated\\s+in|completed|watched|took|enrolled\\s+in|joined)\\s+(?:a\\s+|an\\s+|the\\s+|online\\s+)?(?:seminar|webinar|workshop|conference|session|talk|lecture|bootcamp|meetup|course)\\s+(?:on|about|in|covering|for|titled)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:exposure\\s+to|exposed\\s+to|familiar\\s+with|familiarity\\s+with\\s+(?:the\\s+concept\\s+of\\s+)?|familiariz(?:e|ing)\\s+(?:myself\\s+)?with|basic\\s+awareness\\s+of)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:seeking|looking\\s+for)\\s+(?:a\\s+|an\\s+)?(?:[A-Za-z0-9/+#-]+\\s+){0,3}(?:role|position|job|opportunity|internship|career)\\s+(?:involving|in|using|with|working\\s+with|focused\\s+on|related\\s+to)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+"
            + "|\\b(?:deployed|hosted|pushed|shipped)\\s+(?:the\\s+|an?\\s+|our\\s+|my\\s+)?(?:app(?:lication)?|service|code|portal|site|api|backend|frontend)\\s+(?:to|on|onto)\\s+(?:the\\s+)?(?:existing|shared|company|org(?:anization)?|platform|ops|cloud)?\\s*(?:[^.;,\\n]{0,60}?)\\s+(?:managed|owned|maintained|operated|administered|run)\\s+by\\s+(?:platform\\s+ops|ops\\s+team|infra(?:structure)?\\s+team|another\\s+team|the\\s+team|other\\s+team)\\b"
            + "|\\b(?:observed|watched)\\s+while\\s+(?:a\\s+|an\\s+|the\\s+)?(?:[A-Za-z-]+\\s+){0,2}(?:engineer|developer|architect|colleague|peer|mentor|team)\\s+(?:[^.;,\\n]{0,80})"
            + "|\\b(?:with\\s+)?(?:a\\s+|an\\s+)?(?:strong\\s+)?(?:passion|interest|curiosity|desire|eagerness|enthusiasm)\\s+(?:for|in)\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CERT_TITLE_INLINE_PATTERN = Pattern.compile(
            "\\b(?:certified\\s+(?:in|as)|certification\\s+(?:on|in|of)|certificate\\s+(?:on|in|of)|completed\\s+a\\s+course\\s+(?:titled|in|on))\\s+(?:" + INCIDENTAL_CLAUSE_STOP + ")+",
            Pattern.CASE_INSENSITIVE
    );

    // Phase 3.4c-3 contrast-boundary trigger: stops an excluded ownership clause before a personal
    // action clause (e.g. ", but I personally configured ...", ", while I built ...", ", my role ...").
    private static final Pattern OWNERSHIP_CONTRAST_BOUNDARY = Pattern.compile(
            ",\\s*(?:(?:and|but|while|however|whereas|yet|although|though)\\s+)?(?:(?:(?:i|we)\\s+)?(?:personally\\s+)?(?:have\\s+)?(?:built|building|developed|developing|implemented|implementing|created|creating|maintained|maintaining|managed|managing|optimized|designed|engineered|deployed|configured|integrated|used|using|worked\\s+on|worked\\s+with|working\\s+(?:on|with)|migrated|contributed|authored|wrote|performed)\\b|my\\s+(?:responsibility|role|work|part|focus)\\b)"
            + "|(?:,\\s*|\\s+)(?:but|while|however|whereas|yet|although|though)\\s+(?:i\\s+(?:am|have)\\s+)?(?:personally\\s+)?(?:experienced|proficient|skilled|strong|expert|hands[- ]on)\\s+(?:in|with|on)\\b"
            + "|\\s+(?:and|but|while|however|whereas|yet|although|though)\\s+i\\s+(?:personally\\s+)?(?:have\\s+)?(?:built|developed|implemented|created|maintained|managed|optimized|designed|engineered|deployed|configured|integrated|used|worked\\s+on|worked\\s+with|migrated|contributed|authored|wrote|performed)\\b",
            Pattern.CASE_INSENSITIVE
    );

    // Rule 1: Organization/company-owned technology trigger (EXCLUDED_OWNERSHIP / ORG_OWNERSHIP).
    // Matches only the short fixed trigger; clause end is found iteratively to avoid regex recursion/ReDoS.
    private static final Pattern ORG_OWNERSHIP_START_PATTERN = Pattern.compile(
            "\\b(?:our|the|my)\\s+(?:company|organization|organisation|employer|department|firm|enterprise)(?:'s)?\\s+"
            + "(?:migrated|moved|transitioned|switched|adopted|uses?|used|runs?|running|built|developed|implemented|deployed|managed|maintains?|maintained|owns?|owned)\\b",
            Pattern.CASE_INSENSITIVE
    );

    // Rule 2: Third-party / team-owned technology trigger (EXCLUDED_OWNERSHIP / TEAM_OWNERSHIP).
    // Intentionally excludes infinitive "to build/develop/implement/migrate" and "my team and I" so personal contributions stay intact.
    private static final Pattern TEAM_OWNERSHIP_START_PATTERN = Pattern.compile(
            "\\b(?:(?:(?:collaborated|worked\\s+closely|partnered|coordinated|interfaced)\\s+with|worked\\s+alongside|assisted|supported)\\s+"
            + "(?:a\\s+|the\\s+|cross[- ]functional\\s+)?(?:[A-Za-z-]+\\s+){0,2}(?:team|engineers?|developers?|group|squad|colleagues?|peers?|coworkers?|mentors?|platform\\s+ops)\\s+(?:(?:who|that)\\s+)?"
            + "(?:managing|managed|using|used|running|building|built|maintaining|owning|handling|handled|migrating|migrated|implementing|implemented|deploying|deployed|configuring|configured|integrating|integrated|developing|developed|transitioning|transitioned|switching|switched|adopting|adopted|responsible\\s+for)"
            + "|(?:where\\s+)?(?:the|our|other|their|another|my)\\s+(?:[A-Za-z-]+\\s+){0,2}(?:team|engineers?|developers?|group|squad|colleague|peer|coworker|mentor|platform\\s+ops)(?!\\s+and\\s+i\\b)\\s+(?:(?:who|that)\\s+)?"
            + "(?:uses?|used|runs?|running|managed|maintains?|maintained|handled|owned|deployed|built|developed|migrated|implemented|moved|transitioned|switched|adopted|configured|integrated|created|designed|engineered|architected|administered|refactored|containerized|orchestrated|scaled|automated)"
            + "|(?:managed|owned|implemented|built|developed|deployed|maintained|configured|migrated|operated|supported|handled|administered)\\s+by\\s+(?:(?:an?|the|our|other|their|another)\\s+)?(?:(?:external|third[- ]party)\\s+)?(?:[A-Za-z-]+\\s+){0,2}(?:team|engineers?|developers?|group|squad|platform\\s+ops|ops\\s+team|infra\\s+team|vendors?|consultants?|contractors?|agenc(?:y|ies))"
            + "|(?:(?:the|our|an?|other|their|another|my)\\s+)?(?:(?:external|third[- ]party)\\s+)?(?:[A-Za-z-]+\\s+){0,2}(?:vendors?|consultants?|contractors?|agenc(?:y|ies))\\s+(?:(?:who|that)\\s+)?"
            + "(?:uses?|used|runs?|running|managed|maintains?|maintained|handled|owned|deployed|built|developed|migrated|implemented|moved|transitioned|switched|adopted|configured|integrated|created|designed|engineered|architected|administered|refactored|containerized|orchestrated|scaled|automated)"
            + "|worked\\s+with\\s+(?:a\\s+|the\\s+|our\\s+)?(?:[A-Za-z-]+\\s+){0,2}(?:team|engineers?|developers?|group|squad)\\s+on)\\b",
            Pattern.CASE_INSENSITIVE
    );

    // Phase 3.16 D2: Explicit negative resume statements (never applied inside SKILLS section).
    private static final Pattern RESUME_NEGATION_START_PATTERN = Pattern.compile(
            "\\b(?:no\\s+(?:prior\\s+|previous\\s+|hands[- ]on\\s+|real[- ]world\\s+|production\\s+)?experience\\s+(?:with|in)"
            + "|have\\s+not\\s+(?:worked|used|built|developed|implemented|had\\s+experience)\\s+(?:with|in|on)"
            + "|haven'?t\\s+(?:worked|used|built|developed|implemented)\\s+(?:with|in|on)"
            + "|never\\s+(?:worked|used|built|developed|implemented)\\s+(?:with|in|on)"
            + "|lacks?\\s+(?:hands[- ]on\\s+)?(?:experience|knowledge|proficiency|skills?)\\s+(?:with|in)"
            + "|not\\s+(?:experienced|proficient|skilled|familiar)\\s+(?:with|in)"
            + "|without\\s+(?:prior\\s+|hands[- ]on\\s+)?experience\\s+(?:with|in))\\b",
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
            "\\b(?:duration|role|position|team|company|organization|employer|location|client|dates?|timeline|period|links?|url|github|repo|repository|demo|website|summary|overview|objective|description|note|status|size|award|achievement|workshop|seminar|webinar|course|certification|certificate|credential|license|address|contact|phone|tel|mobile|email|mail|grade|class|score|cgpa|gpa|percentage|marks|category|phase|level|section|department|dept|keywords?|tags?)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern KEYWORD_LABEL_PATTERN = Pattern.compile(
            "\\b(?:keywords?|tags?)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PROJECT_TECH_STACK_LINE_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:technolog(?:y|ies)|tech(?:\\s+stack)?|tools?(?:\\s*(?:&|and|/)\\s*technologies)?|languages?(?:/(?:database(?:s)?|tools?|frameworks?|platforms?))?|databases?|frameworks?|libraries|environment|stack|frontend|backend|skills?\\s*(?:used)?)\\s*[:\\-–—]\\s*(.*)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PROJECT_HYPHEN_STACK_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*).+?\\s+[-–—]\\s+([^-–—]+)$"
    );

    private static final Pattern USAGE_ACTION_CLAUSE_PATTERN = Pattern.compile(
            "(?i)\\b(?:using|utilizing|leveraging|via|worked\\s+on|working\\s+on|worked\\s+with|working\\s+with)\\s+(" + CLAUSE_CHAR + "+)"
            + "|(?i)\\b(?:built|developed|implemented|created|programmed|written|wrote|authored|simulated|automated|designed|engineered|deployed|provisioned|modeled|trained|constructed|configured|integrated|maintained|managed|optimized|tuned|analyzed|tested|validated|supported|led|architected|administered|refactored|monitored|executed|troubleshot|debugged|resolved|delivered|spearheaded|migrated|containerized|orchestrated|scaled|shipped|performed|uploaded|contributed\\s+to)\\s+(" + CLAUSE_CHAR + "+)"
            + "|(?i)\\b(dockerized\\s+" + CLAUSE_CHAR + "+)"
            + "|(?i)\\bserved\\s+((?:static|media|web|rest|api|http|https|ml|ai|model|models|content|traffic|requests?|pages?|files?|data|assets?|images?|videos?|documents?|reports?|artifacts?|endpoints?|microservices?|predictions?|inference)\\b(?:" + CLAUSE_CHAR + "*))"
            + "|(?i:\\b(?:in|with)\\s+)([A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z0-9][A-Za-z0-9#+.]*)?(?:\\s*(?:,|&|(?i:and)|/)\\s*[A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z0-9][A-Za-z0-9#+.]*)?)*)(?!(?i)\\s+(?:19\\d{2}|20\\d{2}|'?\\d{2}|semester|term|break|quarter|session|fall|winter|summer|cohort|code|transfer|network|bic|message|banking|engineering)\\b)"
    );

    private static final Pattern SUMMARY_SKILL_LINE_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:skills?|technical\\s+skills?|core\\s+competencies|technologies|tools?)\\s*[:\\-–—]\\s*(.*)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SUMMARY_USAGE_CLAUSE_PATTERN = Pattern.compile(
            "(?i)\\b(?:proficient|experienced|skilled|specialized|expertise|background|experience|strong|expert|hands[- ]on)\\s+(?:in|with|as|on)\\s+(" + CLAUSE_CHAR + "+)"
            + "|(?i)\\b(?:using|utilizing|leveraging|built|developed|implemented|created|wrote|authored|provisioned|debugged|tuned|validated|leading|maintained|managed|optimized|designed|engineered|deployed|configured|integrated|worked\\s+on|working\\s+with)\\s+(" + CLAUSE_CHAR + "+)"
            + "|(?i)\\b(dockerized\\s+" + CLAUSE_CHAR + "+)"
            + "|(?i:\\bwith\\s+)([A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z0-9][A-Za-z0-9#+.]*)?(?:\\s*(?:,|&|(?i:and)|/)\\s*[A-Z][A-Za-z0-9#+.]+(?:\\s+[A-Z0-9][A-Za-z0-9#+.]*)?)*)"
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
            "\\b(?:i|me|my|we|our|you|your|he|she|they|their|the|a|an|this|that|these|those|is|are|was|were|be|been|being|have|has|had|do|does|did|will|would|could|should|may|might|must|want|wish|hope|plan|seek|seeking|attended|completed|watched|took|enrolled|graduated|joined|read|wrote|spent|studied|studying|learned|recommended|popular|widely|used|about|for|from|during|since|into|onto|through|across|between|while|because|although|however|before|after|last|next(?!(?:\\.js\\b|\\s+js\\b))|every|some|many|various|several|also|still|just|very|really|always|book|article|paper|video|tutorial|class|project|team|role|position|job|work|industry|years?|months?)\\b",
            Pattern.CASE_INSENSITIVE
    );

    /**
     * Phase 3.8 structured job-description requirement breakdown.
     * Only {@code requiredSkills} enters {@link #detectJobSkills(String)} and the authoritative ATS Option B denominator.
     */
    public record JobDescriptionSkills(
            List<String> requiredSkills,
            List<String> preferredSkills,
            List<String> optionalSkills,
            List<String> negatedSkills
    ) {
        public JobDescriptionSkills {
            requiredSkills = requiredSkills != null ? List.copyOf(requiredSkills) : List.of();
            preferredSkills = preferredSkills != null ? List.copyOf(preferredSkills) : List.of();
            optionalSkills = optionalSkills != null ? List.copyOf(optionalSkills) : List.of();
            negatedSkills = negatedSkills != null ? List.copyOf(negatedSkills) : List.of();
        }
    }

    private enum JdSectionMode {
        REQUIRED,
        PREFERRED,
        OPTIONAL
    }

    private static final Pattern JD_OPTIONAL_HEADING_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—\\s]*)(?:optional(?:\\s+(?:skills?|requirements?|qualifications?|technologies|experience))?|bonus(?:\\s+(?:skills?|points?|qualifications?|requirements?|experience))?|extra\\s+credit)\\s*(?:[:\\-–—]\\s*(.*)|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JD_PREFERRED_HEADING_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—\\s]*)(?:preferred(?:\\s+(?:skills?|requirements?|qualifications?|technologies|experience))?|nice[\\s-]+to[\\s-]+have(?:\\s+(?:skills?|requirements?|qualifications?|experience))?|good[\\s-]+to[\\s-]+have(?:\\s+(?:skills?|requirements?|qualifications?|experience))?|desir(?:ed|able)(?:\\s+(?:skills?|requirements?|qualifications?|experience))?|added\\s+advantage|plus(?:\\s+skills?))\\s*(?:[:\\-–—]\\s*(.*)|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JD_REQUIRED_HEADING_PATTERN = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—\\s]*)(?:required(?:\\s+(?:skills?|requirements?|qualifications?|technologies|experience))?|requirements?|must[\\s-]+have(?:\\s+(?:skills?|requirements?|qualifications?|experience))?|essential(?:\\s+(?:skills?|requirements?|qualifications?|experience))?|mandatory(?:\\s+(?:skills?|requirements?|qualifications?|experience))?|minimum\\s+qualifications?|core\\s+skills?|technical\\s+skills?|skills?)\\s*(?:[:\\-–—]\\s*(.*)|$)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JD_NEGATED_CLAUSE_PATTERN = Pattern.compile(
            "\\b(?:"
            + "no\\s+(?:prior\\s+|previous\\s+|direct\\s+|hands[- ]on\\s+)?[^.;\\n]{1,60}?\\b(?:required|needed|necessary|expected|mandatory|experience)"
            + "|not\\s+(?:required|needed|necessary|mandatory|essential|expected|looking\\s+for|seeking)"
            + "|do(?:es)?\\s+not\\s+(?:require|need|expect)"
            + "|don'?t\\s+(?:require|need|expect)"
            + "|without\\s+requiring"
            + "|not\\s+a\\s+requirement"
            + ")\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JD_INLINE_OPTIONAL_PATTERN = Pattern.compile(
            "(?:\\(\\s*(?:optional|bonus)\\s*\\)|\\b(?:is|are)\\s+(?:optional|a\\s+bonus)\\b)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JD_INLINE_PREFERRED_PATTERN = Pattern.compile(
            "(?:\\(\\s*(?:preferred|nice[\\s-]+to[\\s-]+have|good[\\s-]+to[\\s-]+have|plus|desired)\\s*\\)|\\b(?:is|are)\\s+(?:preferred|nice[\\s-]+to[\\s-]+have|good[\\s-]+to[\\s-]+have|a\\s+plus|desirable|desired)\\b)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JD_CONTRAST_SPLIT_PATTERN = Pattern.compile(
            "(?i)(?:,\\s*|\\s+)(?:but|however|although)\\s+"
    );

    private static final Pattern C_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)(?:flat|block|sector|room|plot|tower|building|gate|apartment|apt|suite|unit|ward|cabin)\\s)"
            + "(?<!(?i)(?:category|phase|level|tier|step|series|group|section|schedule|part|option|form|item|model|appendix|exhibit|figure|table)\\s)"
            + "(?<!(?i)objective[-\\s])"
            + "(?<!(?i)grade:\\s)(?<!(?i)grade\\s)(?<!(?i)class:\\s)(?<!(?i)class\\s)(?<!(?i)type-)(?<!(?i)usb-)(?<!(?i)vitamin\\s)"
            + "(?:C(?![\\w+#]|/[oO]|[)\\]]|[-–—](?:type|usb)|(?i:\\s+plus\\s+plus\\b))|c(?=\\s*(?:programming|language)|/(?:c\\+\\+|cpp)))"
    );

    private static final Pattern CPP_PATTERN = Pattern.compile(
            "(?<!\\w)C\\+\\+(?:[ \\t]*(?:98|03|11|14|17|20|23))?(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JAVA_PATTERN = Pattern.compile(
            "(?<!\\w)Java(?:[ \\t]*(?:8|11|17|21|25))?(?!\\w)(?!(?i)[\\s/-]+script\\b)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JS_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!\\.)JS(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern JS_EXCLUDED_PREFIX_PATTERN = Pattern.compile(
            "(?i)(?<!\\w)(?:next|vue|express|node|react)$"
    );

    private static final Pattern NODE_JS_PATTERN = Pattern.compile(
            "(?<!\\w)Node(?:[ \\t]+|-)?JS(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CI_CD_PATTERN = Pattern.compile(
            "(?<!\\w)CI(?:[ \\t]+|-)CD(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SQL_PATTERN = Pattern.compile(
            "(?<!\\w)SQL(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SQL_EXCLUDED_PREFIX_PATTERN = Pattern.compile(
            "(?i)(?<!\\w)(?:postgre|my)$"
    );

    private static final Pattern VUE_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)(?:deja |déjà |point de |en ))Vue(?![\\w-])"
            + "(?!(?i)\\s+(?:cinemas?|theatres?|theaters?|hotels?|apartments?|street|st\\.?|ave\\.?|avenue|road|rd\\.?|resorts?|properties|group))\\b"
    );

    private static final Pattern NON_QUALIFYING_ALIAS_PATTERN = Pattern.compile("(?!)");

    private static final Pattern SPRING_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)(?:cold|hot|coil|leaf|helical|tension|compression|mechanical|gas|air|valve|return)\\s)"
            + "Spring(?![\\w-])"
            + "(?!(?i)\\s*(?:19\\d{2}|20\\d{2}|'?\\d{2}|semester|term|break|quarter|session|fall|winter|summer|cohort|mvc|security|data|cloud|batch|aop|orm|core|xml|webflow|integration|framework))\\b"
    );

    private static final Pattern IOS_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)(?:cisco |juniper |arista |on |tested on |testing on |supported |support for |mdm for |compatible with ))"
            + "iOS(?![\\w-])"
            + "(?!(?i)\\s+(?:routers?|switch(?:es)?|cli|commands?|images?|upgrades?|network(?:ing)?|firewalls?|xe|xr|devices?|users?|browsers?|support|mdm|version|config(?:uration)?))\\b"
    );

    private static final Pattern PIC_PATTERN = Pattern.compile(
            "(?<!\\w)(?:"
            + "PIC\\s*[- ]?(?:10|12|16|18|24|32)[A-Za-z0-9]*\\b"
            + "|(?i:microchip)\\s+PIC\\b"
            + "|PIC\\s+(?i:microcontrollers?|mcus?|family|series|boards?|chips?|programming|firmware)\\b"
            + ")"
    );

    private static final Pattern AWS_LAMBDA_PATTERN = Pattern.compile(
            "(?i)(?:"
            + "(?<!\\w)(?:aws|amazon)\\s+lambda(?!\\w)"
            + "|(?<!\\w)lambda\\s+(?:functions?\\s+(?:on|in)\\s+aws|triggers?|layers?|runtimes?|execution\\s+roles?|cold\\s+starts?|event\\s+sources?)(?!\\w)"
            + "|(?<!\\w)(?:serverless|api\\s+gateway|s3|dynamodb|sqs|sns|cloudwatch|sam|eventbridge)\\b[^.\\n;]{0,40}\\blambda(?!\\w)"
            + "|(?<!\\w)lambda\\b[^.\\n;]{0,40}\\b(?:serverless|api\\s+gateway|s3|dynamodb|sqs|sns|cloudwatch|sam|eventbridge)(?!\\w)"
            + ")"
    );

    private static final Pattern AWS_S3_PATTERN = Pattern.compile(
            "(?i)(?:"
            + "(?<!\\w)(?:aws|amazon)\\s+s3(?!\\w)"
            + "|(?<!\\w)s3\\s+(?:buckets?|objects?|storage|uploads?|downloads?|presigned|pre-signed|static\\s+hosting|lifecycle|versioning|glacier|endpoints?|triggers?|urls?|uris?)(?!\\w)"
            + "|(?<!\\w)(?:bucket|object\\s+storage|cloud\\s+storage|ec2|lambda|iam|cloudfront|rds|dynamodb|sqs|sns|cloudwatch|boto3)\\b[^.\\n;]{0,40}\\bs3(?!\\w)"
            + "|(?<!\\w)s3\\b[^.\\n;]{0,40}\\b(?:bucket|object\\s+storage|cloud\\s+storage|ec2|lambda|iam|cloudfront|rds|dynamodb|sqs|sns|cloudwatch|boto3)(?!\\w)"
            + ")"
    );

    private static final Pattern VISUALIZATION_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)(?:3d|2d|cad|architectural|architecture|audio|music|sound|video|waveform|molecular|medical|game|graphics|product|interior|mindfulness|guided|network topology|topology|structural|geometric|fluid)\\s)"
            + "Visualization(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern NON_DATA_VIS_CONTEXT_PATTERN = Pattern.compile(
            "\\b(?:blender|autocad|solidworks|unreal(?:\\s+engine)?|unity|opengl|maya|revit|cad|3d\\s+(?:model(?:ing)?|mesh|scene|render(?:ing)?)|mesh|shader|fft|spectrum|waveform|audio|sound|music|architectur(?:e|al)|molecular|mri|ct\\s+scan|meditation|mindfulness|robotics|spatial|figma|prototypes?|wireframes?|mockups?|ui\\s+design|ux\\s+design)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DATA_VIS_CONTEXT_PATTERN = Pattern.compile(
            "\\b(?:data\\s+visualization|tableau|power\\s*bi|powerbi|matplotlib|seaborn|plotly|d3\\.js|ggplot|looker|kpi|dashboards?|analytics|charts?|histogram|scatter|heatmap|excel|pandas|bi)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern MCU_8051_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!:)(?<!(?i)(?:port|ticket|issue|bug|order|invoice|id|no\\.?|#|room|ext\\.?|zip|code|pin|build|version|v|pr|ref|case|item|lot|batch|model|line|page|unit|suite|apt|flat)\\s?)"
            + "(?<!(?i)(?:port|ticket|issue|bug|order|invoice|id|no|room|ext|zip|code|pin|build|version|pr|ref|case|item|lot|batch|model|line|page|unit|suite|apt|flat):\\s)"
            + "8051(?!\\w)"
            + "(?!(?i)\\s*(?:px|ms|mb|gb|kb|hz|khz|mhz|ghz|ma|v|w|ohm|street|st\\.?|ave\\.?|road|rd\\.?|blvd\\.?|boulevard|drive|dr\\.?|lane|ln\\.?)\\b)"
            + "(?!(?i)\\s+[A-Za-z]+\\s+(?:street|st\\.?|ave\\.?|avenue|road|rd\\.?|blvd\\.?|boulevard|drive|dr\\.?|lane|ln\\.?)\\b)"
    );

    private static final Pattern EXCEL_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)(?:to|will|can|could|would|should|must|may|might|who|that|help\\s+teams|teams|you|we|they|candidates?)\\s)"
            + "(?:(?:Excel|EXCEL)(?!(?i)\\s+(?:under\\s+(?:pressure|stress|tight|deadlines?)|at\\s+(?:problem|multitasking|communicat|fast|working|learning|managing|leading|handling|balancing)|in\\s+(?:a\\s+)?fast[- ]paced)\\b)"
            + "|excel(?=(?i)\\s+(?:skills?|spreadsheets?|workbooks?|sheets?|macros?|vba|pivots?|charts?|formulas?|tables?|files?|reports?|dashboards?|data|csv|xlsx|functions?|proficienc(?:y|ies)|knowledge|experience|expertise|tools?)\\b))(?!\\w)"
    );

    private static final Pattern SPARK_PATTERN = Pattern.compile(
            "(?<!\\w)Spark(?!\\w)(?!(?i)\\s+(?:ignition|plugs?|gap|of\\s+(?:innovation|creativity|interest|curiosity)|interest|creativity|innovation|ideas?))",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DOCKER_ALIAS_PATTERN = Pattern.compile(
            "(?<!\\w)(?<!(?i)non-)Docker(?:ized|izing|ize)?(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern DATA_PIPELINE_PLURAL_PATTERN = Pattern.compile(
            "(?<!\\w)Data\\s+Pipelines?(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern RESTFUL_SERVICE_PATTERN = Pattern.compile(
            "(?<!\\w)RESTful\\s+(?:APIs?|services?|endpoints?|backends?|web\\s+services?)(?!\\w)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern COMMUNICATION_PATTERN = Pattern.compile(
            "(?<!(?i)electronics\\s*&\\s*)(?<!(?i)electronics\\s+and\\s*)(?<!(?i)tele)(?<!(?i)satellite\\s)(?<!(?i)wireless\\s)(?<!(?i)data\\s)(?<!(?i)mass\\s)(?<!(?i)optical\\s)"
            + "\\bCommunication(?:\\s+Skills?)?\\b(?!(?i)\\s+(?:engineering|systems?|theory|networks?|protocols?|channels?))"
    );

    private static final Pattern SWIFT_PATTERN = Pattern.compile(
            "(?<!\\w)Swift(?![\\w-])(?!(?i)\\s*(?:code|transfer|network|bic|message|banking|response|action|resolution|recovery|delivery|execution|decision|turnaround|escalation|transition|adoption|movement|manner|pace|progress|shift|change|reply|fix|remediation|mitigation|handling|triage|investigation)s?)\\b"
    );

    private static final Pattern ML_PATTERN = Pattern.compile(
            "\\bML\\b|(?i)\\b(?:machine\\s+learning|ai/ml|ml/dl|mlops)\\b|(?i)\\bml\\s+(?:models?|engineers?|pipelines?|algorithms?|training|inference)\\b"
    );

    private static final Pattern DL_PATTERN = Pattern.compile(
            "(?<!(?i)driver'?s?\\s)(?<!(?i)driving\\s)\\bDL\\b(?![\\d-])|(?i)\\b(?:deep\\s+learning|ai/dl|ml/dl)\\b|(?i)\\bdl\\s+(?:models?|engineers?|networks?|training|inference)\\b"
    );

    private static final Pattern DS_PATTERN = Pattern.compile(
            "(?i)\\b(?:data\\s+structures?|ds\\s*&\\s*a(?:lgo(?:rithms?)?)?|ds\\s*/\\s*algo(?:rithms?)?|dsa)\\b"
    );

    private static final Pattern DS_EXCLUDED_PREFIX_PATTERN = Pattern.compile(
            "(?i)(?:cse|b\\.?tech|m\\.?tech|branch|specialization|nintendo)$"
    );

    private static Pattern compileAliasPattern(String alias) {
        if ("C".equals(alias)) {
            return C_PATTERN;
        } else if ("C++".equals(alias)) {
            return CPP_PATTERN;
        } else if ("Java".equals(alias)) {
            return JAVA_PATTERN;
        } else if ("JS".equals(alias)) {
            return JS_PATTERN;
        } else if ("NodeJS".equals(alias)) {
            return NODE_JS_PATTERN;
        } else if ("CI CD".equals(alias)) {
            return CI_CD_PATTERN;
        } else if ("SQL".equals(alias)) {
            return SQL_PATTERN;
        } else if ("Vue".equals(alias)) {
            return VUE_PATTERN;
        } else if ("Spring".equalsIgnoreCase(alias)) {
            return SPRING_PATTERN;
        } else if ("GitHub".equalsIgnoreCase(alias)) {
            return NON_QUALIFYING_ALIAS_PATTERN;
        } else if ("Software Testing".equalsIgnoreCase(alias)) {
            return NON_QUALIFYING_ALIAS_PATTERN;
        } else if ("Bug Fixing".equalsIgnoreCase(alias)) {
            return NON_QUALIFYING_ALIAS_PATTERN;
        } else if ("8051".equals(alias)) {
            return MCU_8051_PATTERN;
        } else if ("iOS".equals(alias)) {
            return IOS_PATTERN;
        } else if ("PIC".equalsIgnoreCase(alias)) {
            return PIC_PATTERN;
        } else if ("Lambda".equalsIgnoreCase(alias)) {
            return AWS_LAMBDA_PATTERN;
        } else if ("S3".equalsIgnoreCase(alias)) {
            return AWS_S3_PATTERN;
        } else if ("Visualization".equalsIgnoreCase(alias)) {
            return VISUALIZATION_PATTERN;
        } else if ("Excel".equals(alias)) {
            return EXCEL_PATTERN;
        } else if ("Spark".equals(alias)) {
            return SPARK_PATTERN;
        } else if ("Docker".equals(alias)) {
            return DOCKER_ALIAS_PATTERN;
        } else if ("Data Pipeline".equalsIgnoreCase(alias)) {
            return DATA_PIPELINE_PLURAL_PATTERN;
        } else if ("RESTful API".equalsIgnoreCase(alias)) {
            return RESTFUL_SERVICE_PATTERN;
        } else if ("Communication".equalsIgnoreCase(alias)) {
            return COMMUNICATION_PATTERN;
        } else if ("Swift".equalsIgnoreCase(alias)) {
            return SWIFT_PATTERN;
        } else if ("ML".equals(alias)) {
            return ML_PATTERN;
        } else if ("DL".equals(alias)) {
            return DL_PATTERN;
        } else if ("DS".equals(alias) || "DS & Algo".equalsIgnoreCase(alias) || "DS/Algo".equalsIgnoreCase(alias)) {
            return DS_PATTERN;
        } else if (alias.indexOf(' ') >= 0) {
            String[] parts = alias.split(" +");
            StringBuilder regex = new StringBuilder("(?<!\\w)");
            for (int i = 0; i < parts.length; i++) {
                if (i > 0) {
                    regex.append("[ \\t]+");
                }
                regex.append(Pattern.quote(parts[i]));
            }
            regex.append("(?!\\w)");
            return Pattern.compile(regex.toString(), Pattern.CASE_INSENSITIVE);
        } else {
            return Pattern.compile("(?<!\\w)" + Pattern.quote(alias) + "(?!\\w)", Pattern.CASE_INSENSITIVE);
        }
    }

    static {
        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            // Build Resume Patterns (all configured aliases)
            List<String> aliases = SkillCatalog.getAliasesForSkill(skill);
            List<Pattern> aliasPatterns = new ArrayList<>();
            for (String alias : aliases) {
                aliasPatterns.add(compileAliasPattern(alias));
            }
            RESUME_PATTERNS.put(skill, Collections.unmodifiableList(aliasPatterns));

            // Build Job Description Patterns from SkillCatalog rules scoped BOTH_JD_AND_RESUME
            // (unmapped canonical skills fall back to their canonical name pattern)
            List<SkillAliasRule> rules = SkillCatalog.getAliasRulesForSkill(skill);
            List<Pattern> jobPatterns = new ArrayList<>();
            List<SkillAliasRule> jobRules = new ArrayList<>();
            if (rules.isEmpty()) {
                jobPatterns.add(compileAliasPattern(skill));
                jobRules.add(null);
            } else {
                for (SkillAliasRule rule : rules) {
                    if (rule.scope() == AliasScope.BOTH_JD_AND_RESUME) {
                        jobPatterns.add(compileAliasPattern(rule.alias()));
                        jobRules.add(rule);
                    }
                }
            }
            JOB_PATTERNS.put(skill, Collections.unmodifiableList(jobPatterns));
            JOB_PATTERN_RULES.put(skill, Collections.unmodifiableList(jobRules));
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
        String[] scanLines = null;

        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            List<Pattern> patterns = RESUME_PATTERNS.get(skill);
            if (patterns == null) {
                continue;
            }
            List<SkillAliasRule> rules = SkillCatalog.getAliasRulesForSkill(skill);
            for (int i = 0; i < patterns.size(); i++) {
                Pattern pattern = patterns.get(i);
                SkillAliasRule rule = i < rules.size() ? rules.get(i) : null;
                boolean matched;
                if (rule != null && ("Visualization".equalsIgnoreCase(rule.alias()) || isDsRule(rule) || isSqlRule(rule) || isJsRule(rule))) {
                    if (scanLines == null) {
                        scanLines = textToScan.split("\\r?\\n");
                    }
                    matched = false;
                    for (String scanLine : scanLines) {
                        if (findQualifyingAliasMatcher(pattern, rule, scanLine) != null) {
                            matched = true;
                            break;
                        }
                    }
                } else {
                    matched = pattern.matcher(textToScan).find();
                }
                if (matched) {
                    detected.add(skill);
                    break;
                }
            }
        }

        return detected.stream().sorted().toList();
    }

    /**
     * Phase 3.4c-1 internal evidence ledger extraction.
     * <p>
     * Preserves provenance ({@code sourceSection}, original {@code sourceLine}, exact
     * {@code matchedText}, {@link EvidenceTier}, {@code reasonCode}, and {@link SkillAliasRule})
     * without altering {@link #detectResumeSkills(String)}, ATS scoring, or public DTOs.
     * Non-qualifying {@link EvidenceTier#CERTIFICATION_MENTION} and {@link EvidenceTier#ASPIRATIONAL}
     * records are captured strictly with {@code countsTowardMatch = false}.
     */
    public SkillEvidenceLedger extractEvidence(String text) {
        if (text == null || text.isBlank()) {
            return SkillEvidenceLedger.empty();
        }

        List<SkillEvidenceRecord> records = new ArrayList<>();
        Map<String, String> sections = sectionParserService.segmentSections(text);
        if (sectionParserService.hasRecognizedSections(sections)) {
            collectStructuredEvidence(sections, records);
        } else {
            collectStructuredUnstructuredEvidence(text, "UNSTRUCTURED", records);
        }
        return new SkillEvidenceLedger(records);
    }

    private void collectStructuredEvidence(Map<String, String> sections, List<SkillEvidenceRecord> records) {
        // 1. Explicit Skills Section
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
                        continue;
                    }
                    if (line.matches("(?i)^[A-Za-z0-9/&\\s]{2,40}\\s*[:\\-–—].*")
                            || line.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]]+.*")
                            || (inExcludedCategory && line.contains(",") && !line.contains("|") && looksLikeSkillList(line))) {
                        inExcludedCategory = false;
                    }
                    if (inExcludedCategory) {
                        continue;
                    }

                    recordExcludedInlineSpans(line, ResumeSectionParserService.SECTION_SKILLS, records);
                    // F1: Apply negation-only guard inside SKILLS (do not apply org/team ownership exclusions here).
                    String skillsNoIncidental = stripIncidentalAndCertMentions(line).trim();
                    String cleanLine = processOwnershipPattern(
                            skillsNoIncidental,
                            RESUME_NEGATION_START_PATTERN,
                            ResumeSectionParserService.SECTION_SKILLS,
                            line,
                            "NEGATED_EXPERIENCE",
                            records
                    ).trim();
                    if (!cleanLine.isEmpty()) {
                        appendMatchedRecords(
                                cleanLine,
                                ResumeSectionParserService.SECTION_SKILLS,
                                line,
                                EvidenceTier.DECLARED_SKILL,
                                null,
                                records
                        );
                    }
                }
            }
        }

        // 2. Projects and Experience Sections
        for (String secKey : List.of(ResumeSectionParserService.SECTION_PROJECTS, ResumeSectionParserService.SECTION_EXPERIENCE)) {
            if (sections.containsKey(secKey)) {
                String secText = sections.get(secKey);
                if (secText != null) {
                    for (String rawLine : secText.split("\\r?\\n")) {
                        String line = rawLine.trim();
                        if (line.isEmpty()) continue;

                        recordExcludedInlineSpans(line, secKey, records);
                        recordOwnershipSpans(stripIncidentalAndCertMentions(line), secKey, line, records);
                        String cleanLine = stripOwnershipClauses(stripIncidentalAndCertMentions(line)).trim();
                        if (cleanLine.isEmpty()) continue;

                        Matcher stackMatcher = PROJECT_TECH_STACK_LINE_PATTERN.matcher(cleanLine);
                        if (stackMatcher.matches()) {
                            appendMatchedRecords(cleanLine, secKey, line, EvidenceTier.DEMONSTRATED, "TECH_STACK_LINE", records);
                            continue;
                        }

                        Matcher colonMatcher = PROJECT_COLON_LIST_PATTERN.matcher(cleanLine);
                        if (colonMatcher.matches()) {
                            String label = colonMatcher.group(1).trim();
                            String rest = colonMatcher.group(2).trim();
                            if (PROJECT_EXCLUDED_LABEL_PATTERN.matcher(label).find()) {
                                if (KEYWORD_LABEL_PATTERN.matcher(label).find() && !rest.isEmpty()) {
                                    appendMatchedRecords(rest, secKey, line, EvidenceTier.KEYWORD_ONLY, "KEYWORD_LABEL", records);
                                }
                                continue;
                            }
                            if (!NON_TECH_METADATA_PATTERN.matcher(label).find()
                                    && !NON_TECH_METADATA_PATTERN.matcher(rest).find()
                                    && !rest.isEmpty()
                                    && !isTightNumericColonValue(cleanLine, colonMatcher.start(2), rest)) {
                                appendMatchedRecords(rest, secKey, line, EvidenceTier.DEMONSTRATED, "COLON_METADATA", records);
                            }
                        }

                        if (cleanLine.contains("|")) {
                            String[] parts = cleanLine.split("\\|");
                            for (int i = 1; i < parts.length; i++) {
                                String segment = parts[i].trim();
                                if (!segment.isEmpty() && !NON_TECH_METADATA_PATTERN.matcher(segment).find()) {
                                    appendMatchedRecords(segment, secKey, line, EvidenceTier.DEMONSTRATED, "PIPE_SEGMENT", records);
                                }
                            }
                        }

                        Matcher hyphenStackMatcher = PROJECT_HYPHEN_STACK_PATTERN.matcher(cleanLine);
                        if (hyphenStackMatcher.matches()) {
                            String trailing = hyphenStackMatcher.group(1).trim();
                            if (!trailing.isEmpty()
                                    && !NON_TECH_METADATA_PATTERN.matcher(trailing).find()
                                    && looksLikeSkillList(trailing)) {
                                appendMatchedRecords(trailing, secKey, line, EvidenceTier.DEMONSTRATED, "TECH_STACK_LINE", records);
                            }
                        }

                        Matcher parenMatcher = PARENTHESIZED_TEXT_PATTERN.matcher(cleanLine);
                        while (parenMatcher.find()) {
                            String inside = parenMatcher.group(1).trim();
                            if (!NON_TECH_METADATA_PATTERN.matcher(inside).find()) {
                                appendMatchedRecords(inside, secKey, line, EvidenceTier.DEMONSTRATED, "PARENTHESIZED_LIST", records);
                            }
                        }

                        Matcher actionMatcher = USAGE_ACTION_CLAUSE_PATTERN.matcher(cleanLine);
                        while (actionMatcher.find()) {
                            for (int g = 1; g <= actionMatcher.groupCount(); g++) {
                                String group = actionMatcher.group(g);
                                if (group != null && !group.isBlank()) {
                                    appendMatchedRecords(group.trim(), secKey, line, EvidenceTier.DEMONSTRATED, "ACTION_CLAUSE", records);
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Summary Section
        if (sections.containsKey(ResumeSectionParserService.SECTION_SUMMARY)) {
            String summaryText = sections.get(ResumeSectionParserService.SECTION_SUMMARY);
            if (summaryText != null) {
                for (String rawLine : summaryText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) continue;

                    recordExcludedInlineSpans(line, ResumeSectionParserService.SECTION_SUMMARY, records);
                    recordOwnershipSpans(stripIncidentalAndCertMentions(line), ResumeSectionParserService.SECTION_SUMMARY, line, records);
                    String cleanLine = stripOwnershipClauses(stripIncidentalAndCertMentions(line)).trim();
                    if (cleanLine.isEmpty()) continue;

                    Matcher skillLineMatcher = SUMMARY_SKILL_LINE_PATTERN.matcher(cleanLine);
                    if (skillLineMatcher.matches()) {
                        appendMatchedRecords(cleanLine, ResumeSectionParserService.SECTION_SUMMARY, line, EvidenceTier.DECLARED_SKILL, "SUMMARY_SKILL_LINE", records);
                        continue;
                    }

                    Matcher usageMatcher = SUMMARY_USAGE_CLAUSE_PATTERN.matcher(cleanLine);
                    while (usageMatcher.find()) {
                        for (int g = 1; g <= usageMatcher.groupCount(); g++) {
                            String group = usageMatcher.group(g);
                            if (group != null && !group.isBlank()) {
                                appendMatchedRecords(group.trim(), ResumeSectionParserService.SECTION_SUMMARY, line, EvidenceTier.DEMONSTRATED, "SUMMARY_USAGE_CLAUSE", records);
                            }
                        }
                    }
                }
            }
        }

        // 4. Header / Preamble Section
        if (sections.containsKey(ResumeSectionParserService.SECTION_HEADER)) {
            String headerText = sections.get(ResumeSectionParserService.SECTION_HEADER);
            if (headerText != null) {
                for (String rawLine : headerText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) continue;
                    if (CONTACT_LINE_PATTERN.matcher(line).matches()) {
                        continue;
                    }
                    if (INTEREST_HOBBY_LINE_PATTERN.matcher(line).find()) {
                        continue;
                    }
                    collectStructuredUnstructuredEvidence(line, ResumeSectionParserService.SECTION_HEADER, records);
                }
            }
        }

        // 5. Education Section (coursework only — parity with existing behavior)
        if (sections.containsKey(ResumeSectionParserService.SECTION_EDUCATION)) {
            String eduText = sections.get(ResumeSectionParserService.SECTION_EDUCATION);
            if (eduText != null) {
                for (String rawLine : eduText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) continue;

                    recordExcludedInlineSpans(line, ResumeSectionParserService.SECTION_EDUCATION, records);
                    String cleanLine = stripIncidentalAndCertMentions(line).trim();
                    if (cleanLine.isEmpty()) continue;

                    Matcher cwMatcher = EDUCATION_COURSEWORK_LINE_PATTERN.matcher(cleanLine);
                    if (cwMatcher.find()) {
                        String coursework = cwMatcher.group(1);
                        if (coursework != null && !coursework.isBlank()) {
                            appendMatchedRecords(coursework.trim(), ResumeSectionParserService.SECTION_EDUCATION, line, EvidenceTier.COURSEWORK_ONLY, "RELEVANT_COURSEWORK", records);
                        }
                    }
                }
            }
        }

        // 6. Certifications Section (informational provenance only — NEVER qualifies in parity mode)
        if (sections.containsKey(ResumeSectionParserService.SECTION_CERTIFICATIONS)) {
            String certText = sections.get(ResumeSectionParserService.SECTION_CERTIFICATIONS);
            if (certText != null) {
                for (String rawLine : certText.split("\\r?\\n")) {
                    String line = rawLine.trim();
                    if (line.isEmpty()) continue;
                    appendMatchedRecords(line, ResumeSectionParserService.SECTION_CERTIFICATIONS, line, EvidenceTier.CERTIFICATION_MENTION, "CERTIFICATIONS_SECTION", records);
                }
            }
        }
    }

    private void collectStructuredUnstructuredEvidence(
            String text,
            String sourceSection,
            List<SkillEvidenceRecord> records
    ) {
        boolean inExcludedCategory = false;
        for (String rawLine : text.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                inExcludedCategory = false;
                continue;
            }
            if (INTEREST_HOBBY_LINE_PATTERN.matcher(line).find()
                    || UNRELATED_SECTION_HEADING_PATTERN.matcher(line).matches()) {
                inExcludedCategory = true;
                continue;
            }
            if (CONTACT_LINE_PATTERN.matcher(line).matches()) {
                continue;
            }
            if (line.matches("(?i)^[A-Za-z0-9/&\\s]{2,40}\\s*[:\\-–—].*")
                    || line.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]]+.*")) {
                inExcludedCategory = false;
            }
            if (inExcludedCategory) {
                continue;
            }

            recordExcludedInlineSpans(line, sourceSection, records);
            recordOwnershipSpans(stripIncidentalAndCertMentions(line), sourceSection, line, records);
            String cleanLine = stripOwnershipClauses(stripIncidentalAndCertMentions(line)).trim();
            if (cleanLine.isEmpty()) {
                continue;
            }

            for (String segment : cleanLine.split("(?<=[.!?])\\s+")) {
                String seg = segment.trim();
                if (seg.isEmpty()) {
                    continue;
                }

                if (PROJECT_TECH_STACK_LINE_PATTERN.matcher(seg).matches()
                        || SUMMARY_SKILL_LINE_PATTERN.matcher(seg).matches()) {
                    appendMatchedRecords(seg, sourceSection, line, EvidenceTier.DECLARED_SKILL, "EXPLICIT_SKILL_LABEL", records);
                    continue;
                }

                Matcher colonMatcher = PROJECT_COLON_LIST_PATTERN.matcher(seg);
                boolean matchedExcludedLabel = false;
                if (colonMatcher.matches()) {
                    String label = colonMatcher.group(1).trim();
                    String rest = colonMatcher.group(2).trim();
                    if (PROJECT_EXCLUDED_LABEL_PATTERN.matcher(label).find()) {
                        if (KEYWORD_LABEL_PATTERN.matcher(label).find() && !rest.isEmpty()) {
                            appendMatchedRecords(rest, sourceSection, line, EvidenceTier.KEYWORD_ONLY, "KEYWORD_LABEL", records);
                        }
                        matchedExcludedLabel = true;
                    } else if (!NON_TECH_METADATA_PATTERN.matcher(label).find()
                            && !NON_TECH_METADATA_PATTERN.matcher(rest).find()
                            && !rest.isEmpty()
                            && !isTightNumericColonValue(seg, colonMatcher.start(2), rest)) {
                        appendMatchedRecords(rest, sourceSection, line, EvidenceTier.DECLARED_SKILL, "COLON_METADATA", records);
                    }
                }
                if (matchedExcludedLabel) {
                    continue;
                }

                if (seg.contains("|")) {
                    String[] parts = seg.split("\\|");
                    for (int i = 1; i < parts.length; i++) {
                        String part = parts[i].trim();
                        if (!part.isEmpty() && !NON_TECH_METADATA_PATTERN.matcher(part).find()) {
                            appendMatchedRecords(part, sourceSection, line, EvidenceTier.DECLARED_SKILL, "PIPE_SEGMENT", records);
                        }
                    }
                }

                Matcher parenMatcher = PARENTHESIZED_TEXT_PATTERN.matcher(seg);
                while (parenMatcher.find()) {
                    String inside = parenMatcher.group(1).trim();
                    if (!NON_TECH_METADATA_PATTERN.matcher(inside).find()) {
                        appendMatchedRecords(inside, sourceSection, line, EvidenceTier.DECLARED_SKILL, "PARENTHESIZED_LIST", records);
                    }
                }

                boolean hasClauseEvidence = false;
                if (!HEADER_PROSE_START_PATTERN.matcher(seg).find()
                        && UNSTRUCTURED_PROFICIENCY_PATTERN.matcher(seg).find()) {
                    appendMatchedRecords(seg, sourceSection, line, EvidenceTier.DEMONSTRATED, "PROFICIENCY_CLAUSE", records);
                    hasClauseEvidence = true;
                } else {
                    Matcher actionMatcher = USAGE_ACTION_CLAUSE_PATTERN.matcher(seg);
                    while (actionMatcher.find()) {
                        for (int g = 1; g <= actionMatcher.groupCount(); g++) {
                            String group = actionMatcher.group(g);
                            if (group != null && !group.isBlank()) {
                                appendMatchedRecords(group.trim(), sourceSection, line, EvidenceTier.DEMONSTRATED, "ACTION_CLAUSE", records);
                                hasClauseEvidence = true;
                            }
                        }
                    }
                    Matcher summaryMatcher = SUMMARY_USAGE_CLAUSE_PATTERN.matcher(seg);
                    while (summaryMatcher.find()) {
                        for (int g = 1; g <= summaryMatcher.groupCount(); g++) {
                            String group = summaryMatcher.group(g);
                            if (group != null && !group.isBlank()) {
                                appendMatchedRecords(group.trim(), sourceSection, line, EvidenceTier.DEMONSTRATED, "SUMMARY_USAGE_CLAUSE", records);
                                hasClauseEvidence = true;
                            }
                        }
                    }
                }

                if (!hasClauseEvidence && looksLikeSkillList(seg)) {
                    appendMatchedRecords(seg, sourceSection, line, EvidenceTier.DECLARED_SKILL, "CONCISE_SKILL_LIST", records);
                }
            }
        }
    }

    private void recordOwnershipSpans(
            String textWithoutIncidental,
            String sourceSection,
            String originalLine,
            List<SkillEvidenceRecord> records
    ) {
        if (textWithoutIncidental == null || textWithoutIncidental.isBlank()) {
            return;
        }
        String withoutOrg = processOwnershipPattern(
                textWithoutIncidental,
                ORG_OWNERSHIP_START_PATTERN,
                sourceSection,
                originalLine,
                "ORG_OWNERSHIP",
                records
        );
        String withoutTeam = processOwnershipPattern(
                withoutOrg,
                TEAM_OWNERSHIP_START_PATTERN,
                sourceSection,
                originalLine,
                "TEAM_OWNERSHIP",
                records
        );
        processOwnershipPattern(
                withoutTeam,
                RESUME_NEGATION_START_PATTERN,
                sourceSection,
                originalLine,
                "NEGATED_EXPERIENCE",
                records
        );
    }

    private String stripOwnershipClauses(String line) {
        if (line == null || line.isBlank()) {
            return "";
        }
        String withoutOrg = processOwnershipPattern(line, ORG_OWNERSHIP_START_PATTERN, null, null, null, null);
        String withoutTeam = processOwnershipPattern(withoutOrg, TEAM_OWNERSHIP_START_PATTERN, null, null, null, null);
        return processOwnershipPattern(withoutTeam, RESUME_NEGATION_START_PATTERN, null, null, null, null);
    }

    private String processOwnershipPattern(
            String input,
            Pattern startPattern,
            String sourceSection,
            String originalLine,
            String reasonCode,
            List<SkillEvidenceRecord> records
    ) {
        Matcher matcher = startPattern.matcher(input);
        StringBuilder out = new StringBuilder(input.length());
        int cursor = 0;
        while (matcher.find()) {
            if (matcher.start() < cursor) {
                continue;
            }
            int spanEnd = findOwnershipClauseEnd(input, matcher.end());
            if (spanEnd <= matcher.start()) {
                continue;
            }
            out.append(input, cursor, matcher.start()).append(' ');
            if (records != null) {
                String span = input.substring(matcher.start(), spanEnd).trim();
                if (!span.isEmpty()) {
                    appendMatchedRecords(span, sourceSection, originalLine, EvidenceTier.EXCLUDED_OWNERSHIP, reasonCode, records);
                }
            }
            cursor = spanEnd;
        }
        out.append(input, cursor, input.length());
        return out.toString();
    }

    /**
     * Iterative O(n) clause boundary finder — preserves dotted tech names (Node.js, React.js, v2.0)
     * while stopping cleanly at ';', newlines, sentence-ending '.', and personal contrast boundaries.
     */
    private int findOwnershipClauseEnd(String text, int start) {
        int len = text.length();
        int hardEnd = len;
        for (int i = start; i < len; i++) {
            char c = text.charAt(i);
            if (c == ';' || c == '\n' || c == '\r') {
                hardEnd = i;
                break;
            }
            if (c == '.') {
                boolean isSentenceEnd = (i + 1 >= len)
                        || Character.isWhitespace(text.charAt(i + 1))
                        || text.charAt(i + 1) == '.'
                        || text.charAt(i + 1) == ';'
                        || text.charAt(i + 1) == '\n'
                        || text.charAt(i + 1) == '\r';
                if (isSentenceEnd) {
                    hardEnd = i;
                    break;
                }
            }
        }
        Matcher contrast = OWNERSHIP_CONTRAST_BOUNDARY.matcher(text.substring(start, hardEnd));
        if (contrast.find()) {
            return start + contrast.start();
        }
        return hardEnd;
    }

    private void recordExcludedInlineSpans(String line, String sourceSection, List<SkillEvidenceRecord> records) {
        Matcher incidentalMatcher = INCIDENTAL_MENTION_PATTERN.matcher(line);
        while (incidentalMatcher.find()) {
            String span = incidentalMatcher.group().trim();
            if (!span.isEmpty()) {
                appendMatchedRecords(span, sourceSection, line, EvidenceTier.ASPIRATIONAL, "INCIDENTAL_MENTION", records);
            }
        }
        String withoutIncidental = INCIDENTAL_MENTION_PATTERN.matcher(line).replaceAll(" ");
        Matcher certMatcher = CERT_TITLE_INLINE_PATTERN.matcher(withoutIncidental);
        while (certMatcher.find()) {
            String span = certMatcher.group().trim();
            if (!span.isEmpty()) {
                appendMatchedRecords(span, sourceSection, line, EvidenceTier.CERTIFICATION_MENTION, "INLINE_CERT", records);
            }
        }
    }

    private void appendMatchedRecords(
            String clause,
            String sourceSection,
            String originalLine,
            EvidenceTier tier,
            String reasonCode,
            List<SkillEvidenceRecord> records
    ) {
        if (clause == null || clause.isBlank()) {
            return;
        }
        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            List<Pattern> patterns = RESUME_PATTERNS.get(skill);
            if (patterns == null) {
                continue;
            }
            List<SkillAliasRule> rules = SkillCatalog.getAliasRulesForSkill(skill);
            for (int i = 0; i < patterns.size(); i++) {
                SkillAliasRule rule = i < rules.size() ? rules.get(i) : null;
                Matcher matcher = findQualifyingAliasMatcher(patterns.get(i), rule, clause);
                if (matcher != null) {
                    records.add(new SkillEvidenceRecord(
                            skill,
                            matcher.group(),
                            sourceSection,
                            originalLine,
                            tier,
                            reasonCode,
                            rule,
                            tier.countsTowardMatchInParityMode(),
                            SkillCatalog.CATALOG_VERSION
                    ));
                    break;
                }
            }
        }
    }

    private boolean isTightNumericColonValue(String line, int restStart, String rest) {
        return restStart > 0
                && line.charAt(restStart - 1) == ':'
                && !rest.isEmpty()
                && Character.isDigit(rest.charAt(0));
    }

    private boolean isDsRule(SkillAliasRule rule) {
        String alias = rule.alias();
        return "DS".equals(alias) || "DS & Algo".equalsIgnoreCase(alias) || "DS/Algo".equalsIgnoreCase(alias);
    }

    private boolean isSqlRule(SkillAliasRule rule) {
        return "SQL".equals(rule.alias());
    }

    private boolean isJsRule(SkillAliasRule rule) {
        return "JS".equals(rule.alias());
    }

    private boolean isExcludedJsMatch(String text, int matchStart) {
        int end = matchStart;
        boolean sawSeparator = false;
        while (end > 0) {
            char c = text.charAt(end - 1);
            if (c == ' ' || c == '\t') {
                end--;
                sawSeparator = true;
            } else {
                break;
            }
        }
        if (!sawSeparator && end > 0 && text.charAt(end - 1) == '-') {
            end--;
            sawSeparator = true;
        }
        if (!sawSeparator || end == 0) {
            return false;
        }
        int windowStart = Math.max(0, end - 16);
        return JS_EXCLUDED_PREFIX_PATTERN.matcher(text.substring(windowStart, end)).find();
    }

    private boolean isExcludedSqlMatch(String text, int matchStart) {
        int end = matchStart;
        while (end > 0) {
            char c = text.charAt(end - 1);
            if (c == ' ' || c == '\t') {
                end--;
            } else {
                break;
            }
        }
        if (end == 0) {
            return false;
        }
        int windowStart = Math.max(0, end - 16);
        return SQL_EXCLUDED_PREFIX_PATTERN.matcher(text.substring(windowStart, end)).find();
    }

    private boolean isExcludedDsMatch(String text, int matchStart) {
        int end = matchStart;
        while (end > 0) {
            char c = text.charAt(end - 1);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f' || c == '\u000B'
                    || c == '(' || c == '-') {
                end--;
            } else {
                break;
            }
        }
        if (end == 0) {
            return false;
        }
        int windowStart = Math.max(0, end - 20);
        return DS_EXCLUDED_PREFIX_PATTERN.matcher(text.substring(windowStart, end)).find();
    }

    private Matcher findQualifyingAliasMatcher(Pattern pattern, SkillAliasRule rule, String clause) {
        Matcher matcher = pattern.matcher(clause);
        while (matcher.find()) {
            if (rule != null && isDsRule(rule) && isExcludedDsMatch(clause, matcher.start())) {
                continue;
            }
            if (rule != null && isSqlRule(rule) && isExcludedSqlMatch(clause, matcher.start())) {
                continue;
            }
            if (rule != null && isJsRule(rule) && isExcludedJsMatch(clause, matcher.start())) {
                continue;
            }
            if (rule != null
                    && "Visualization".equalsIgnoreCase(rule.alias())
                    && NON_DATA_VIS_CONTEXT_PATTERN.matcher(clause).find()
                    && !DATA_VIS_CONTEXT_PATTERN.matcher(clause).find()) {
                return null;
            }
            return matcher;
        }
        return null;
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
            if (INTEREST_HOBBY_LINE_PATTERN.matcher(line).find()
                    || UNRELATED_SECTION_HEADING_PATTERN.matcher(line).matches()) {
                inExcludedCategory = true;
                continue;
            }
            if (CONTACT_LINE_PATTERN.matcher(line).matches()) {
                continue;
            }
            if (line.matches("(?i)^[A-Za-z0-9/&\\s]{2,40}\\s*[:\\-–—].*")
                    || line.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]]+.*")) {
                inExcludedCategory = false;
            }
            if (inExcludedCategory) {
                continue;
            }

            String cleanLine = stripOwnershipClauses(stripIncidentalAndCertMentions(line)).trim();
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
                            && !rest.isEmpty()
                            && !isTightNumericColonValue(seg, colonMatcher.start(2), rest)) {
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
                            || line.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]]+.*")
                            || (inExcludedCategory && line.contains(",") && !line.contains("|") && looksLikeSkillList(line))) {
                        inExcludedCategory = false;
                    }

                    if (inExcludedCategory) {
                        continue;
                    }

                    // F1: Apply negation-only guard inside SKILLS (parity with extractEvidence).
                    String skillsNoIncidental = stripIncidentalAndCertMentions(line).trim();
                    String cleanLine = processOwnershipPattern(
                            skillsNoIncidental,
                            RESUME_NEGATION_START_PATTERN,
                            null,
                            null,
                            null,
                            null
                    ).trim();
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

                        String cleanLine = stripOwnershipClauses(stripIncidentalAndCertMentions(line)).trim();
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
                                    && !rest.isEmpty()
                                    && !isTightNumericColonValue(cleanLine, colonMatcher.start(2), rest)) {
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

                        // Check for hyphenated project stack lines e.g. "E-Commerce Platform - React, Node.js, MongoDB"
                        Matcher hyphenStackMatcher = PROJECT_HYPHEN_STACK_PATTERN.matcher(cleanLine);
                        if (hyphenStackMatcher.matches()) {
                            String trailing = hyphenStackMatcher.group(1).trim();
                            if (!trailing.isEmpty()
                                    && !NON_TECH_METADATA_PATTERN.matcher(trailing).find()
                                    && looksLikeSkillList(trailing)) {
                                sb.append(trailing).append("\n");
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

                    String cleanLine = stripOwnershipClauses(stripIncidentalAndCertMentions(line)).trim();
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

    /**
     * Extracts structured job-description skills grouped into required, preferred, optional, and negated buckets.
     * Preserves deterministic {@link SkillCatalog#CANONICAL_SKILLS} ordering and ensures a skill positively
     * required in one clause is never demoted by a preferred/optional/negated mention elsewhere.
     */
    public JobDescriptionSkills extractJobDescriptionSkills(String jobDescription) {
        if (jobDescription == null || jobDescription.isBlank()) {
            return new JobDescriptionSkills(List.of(), List.of(), List.of(), List.of());
        }

        Set<String> required = new HashSet<>();
        Set<String> preferred = new HashSet<>();
        Set<String> optional = new HashSet<>();
        Set<String> negated = new HashSet<>();

        JdSectionMode currentMode = JdSectionMode.REQUIRED;
        for (String rawLine : jobDescription.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                continue;
            }

            for (String segment : line.split("(?<=[.!?])\\s+")) {
                String seg = segment.trim();
                if (seg.isEmpty()) {
                    continue;
                }

                // Split inline semicolon-delimited labeled headings (e.g., "Java; Preferred: AWS")
                for (String part : seg.split(";\\s*")) {
                    String clause = part.trim();
                    if (clause.isEmpty()) {
                        continue;
                    }

                    Matcher optHeading = JD_OPTIONAL_HEADING_PATTERN.matcher(clause);
                    if (optHeading.matches()) {
                        currentMode = JdSectionMode.OPTIONAL;
                        String body = optHeading.group(1);
                        if (body != null && !body.isBlank()) {
                            classifyJdClause(body.trim(), currentMode, required, preferred, optional, negated);
                        }
                        continue;
                    }

                    Matcher prefHeading = JD_PREFERRED_HEADING_PATTERN.matcher(clause);
                    if (prefHeading.matches()) {
                        currentMode = JdSectionMode.PREFERRED;
                        String body = prefHeading.group(1);
                        if (body != null && !body.isBlank()) {
                            classifyJdClause(body.trim(), currentMode, required, preferred, optional, negated);
                        }
                        continue;
                    }

                    Matcher reqHeading = JD_REQUIRED_HEADING_PATTERN.matcher(clause);
                    if (reqHeading.matches()) {
                        currentMode = JdSectionMode.REQUIRED;
                        String body = reqHeading.group(1);
                        if (body != null && !body.isBlank()) {
                            classifyJdClause(body.trim(), currentMode, required, preferred, optional, negated);
                        }
                        continue;
                    }

                    classifyJdClause(clause, currentMode, required, preferred, optional, negated);
                }
            }
        }

        // Positive required evidence wins over preferred/optional/negated elsewhere in the JD
        preferred.removeAll(required);
        optional.removeAll(required);
        negated.removeAll(required);

        return new JobDescriptionSkills(
                orderByCanonicalCatalog(required),
                orderByCanonicalCatalog(preferred),
                orderByCanonicalCatalog(optional),
                orderByCanonicalCatalog(negated)
        );
    }

    private void classifyJdClause(
            String clause,
            JdSectionMode sectionMode,
            Set<String> required,
            Set<String> preferred,
            Set<String> optional,
            Set<String> negated
    ) {
        String[] subClauses = JD_CONTRAST_SPLIT_PATTERN.split(clause);
        for (String rawSub : subClauses) {
            String sub = rawSub.trim();
            if (sub.isEmpty()) {
                continue;
            }
            Set<String> target;
            if (JD_NEGATED_CLAUSE_PATTERN.matcher(sub).find()) {
                target = negated;
            } else if (JD_INLINE_OPTIONAL_PATTERN.matcher(sub).find()) {
                target = optional;
            } else if (JD_INLINE_PREFERRED_PATTERN.matcher(sub).find()) {
                target = preferred;
            } else {
                target = switch (sectionMode) {
                    case OPTIONAL -> optional;
                    case PREFERRED -> preferred;
                    case REQUIRED -> required;
                };
            }
            collectJobSkillsFromClause(sub, target);
        }
    }

    private void collectJobSkillsFromClause(String clause, Set<String> target) {
        String sanitizedClause = JobRequirementIntelligenceService.stripNamedCertificationTitles(clause);
        if (sanitizedClause.isBlank()) {
            return;
        }
        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            if (target.contains(skill)) {
                continue;
            }
            List<Pattern> patterns = JOB_PATTERNS.get(skill);
            if (patterns == null || patterns.isEmpty()) {
                continue;
            }
            List<SkillAliasRule> rules = JOB_PATTERN_RULES.get(skill);
            for (int i = 0; i < patterns.size(); i++) {
                Pattern pattern = patterns.get(i);
                SkillAliasRule rule = (rules != null && i < rules.size()) ? rules.get(i) : null;
                boolean matched;
                if (rule != null && (isSqlRule(rule) || isDsRule(rule) || isJsRule(rule))) {
                    matched = findQualifyingAliasMatcher(pattern, rule, sanitizedClause) != null;
                } else {
                    matched = pattern.matcher(sanitizedClause).find();
                }
                if (matched) {
                    target.add(skill);
                    break;
                }
            }
        }
    }

    private List<String> orderByCanonicalCatalog(Set<String> skills) {
        if (skills.isEmpty()) {
            return Collections.emptyList();
        }
        List<String> ordered = new ArrayList<>(skills.size());
        for (String canonical : SkillCatalog.CANONICAL_SKILLS) {
            if (skills.contains(canonical)) {
                ordered.add(canonical);
            }
        }
        return ordered;
    }

    public List<String> detectJobSkills(String jobDescription) {
        return extractJobDescriptionSkills(jobDescription).requiredSkills();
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
