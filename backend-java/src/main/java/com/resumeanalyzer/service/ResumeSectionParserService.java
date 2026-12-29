package com.resumeanalyzer.service;

import com.resumeanalyzer.dto.ResumeSummaryDto;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class ResumeSectionParserService {

    // Canonical Section Types
    public static final String SECTION_HEADER = "HEADER";
    public static final String SECTION_EDUCATION = "EDUCATION";
    public static final String SECTION_PROJECTS = "PROJECTS";
    public static final String SECTION_CERTIFICATIONS = "CERTIFICATIONS";
    public static final String SECTION_SKILLS = "SKILLS";
    public static final String SECTION_EXPERIENCE = "EXPERIENCE";
    public static final String SECTION_SUMMARY = "SUMMARY";
    public static final String SECTION_OTHER = "OTHER";

    // Standalone Line Heading Patterns
    private static final Pattern EDUCATION_HEADING_LINE = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:education(?:al)?(?:\\s+(?:background|qualifications?|history|details))?|academic(?:\\s+(?:background|qualifications?|history|details|credentials))?|academics|qualifications?)\\s*[:\\-–—]?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern PROJECTS_HEADING_LINE = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:"
            + "(?:(?:key|academic|personal|technical|selected|major|mini|relevant|capstone|software|industry|coursework|training|practical)\\s*(?:&|and|/)?\\s*)?(?:training(?:s)?\\s*(?:&|and|/)\\s*)?projects?(?:\\s+(?:experience|portfolio|details|work|undertaken|accomplishments))?"
            + "|projects?\\s*(?:&|and|/)\\s*(?:training(?:s)?|internships?)"
            + "|training(?:s)?\\s*(?:&|and|/)\\s*projects?"
            + ")\\s*[:\\-–—]?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CERTIFICATIONS_HEADING_LINE = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:(?:licenses?\\s*(?:&|and)\\s*)?certifications?|certificates?|(?:professional\\s+)?certifications?|credentials?|(?:courses?\\s*(?:&|and)\\s*)?certifications?|certifications?\\s*(?:&|and)\\s*(?:licenses?|courses?)|online\\s+courses?)\\s*[:\\-–—]?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SKILLS_HEADING_LINE = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:(?:technical|interpersonal|soft|core|key)?\\s*skills?(?:\\s*(?:&|and)\\s*(?:technologies|tools|abilities))?|(?:technical|core|key)?\\s*competencies|key\\s+skills?|technologies|tools?(?:\\s*(?:&|and)\\s*technologies)?|areas?\\s+of\\s+expertise|tech\\s+stack)\\s*[:\\-–—]?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern EXPERIENCE_HEADING_LINE = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:(?:work|professional|employment|industry)\\s+experience|(?:work|employment)\\s+history|experience|internships?(?:\\s+experience)?|career\\s+history)\\s*[:\\-–—]?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern SUMMARY_HEADING_LINE = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:(?:professional|executive|career)?\\s*summary|career\\s+objective|objective|about\\s+me|profile|bio)\\s*[:\\-–—]?$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern OTHER_HEADING_LINE = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:"
            + "(?:key|notable|major|career|academic|scholastic|college)?\\s*achievements?(?:\\s*(?:&|and|/)\\s*(?:awards?|honors?|extracurricular(?:\\s+activities)?|activities|co[- ]curricular(?:\\s+activities)?))?"
            + "|(?:awards?\\s*(?:&|and|/)\\s*honors?|honors?\\s*(?:&|and|/)\\s*awards?|awards?|honors?)"
            + "|(?:co[- ]curricular|extra[- ]curricular|extracurricular)(?:\\s*(?:&|and|/)\\s*(?:co[- ]curricular|extra[- ]curricular|extracurricular))*(?:\\s+(?:activities|achievements?))?"
            + "|(?:achievements?\\s*(?:&|and|/)\\s*)?(?:co[- ]curricular|extra[- ]curricular|extracurricular)(?:\\s+activities)?"
            + "|leadership(?:\\s*(?:&|and|/)\\s*(?:activities|experience))?"
            + "|publications?|patents?|languages?(?:\\s+known)?|interests?(?:\\s*(?:&|and)\\s*hobbies)?|hobbies|references?|volunteering(?:\\s+experience)?"
            + "|personal\\s+details|activities"
            + ")\\s*[:\\-–—]?$",
            Pattern.CASE_INSENSITIVE
    );

    // Inline Heading Pattern (with colon, e.g. "Education: B.Tech ... Certifications: AWS ...")
    private static final Pattern INLINE_HEADING_PATTERN = Pattern.compile(
            "(?:^|(?<=[\\n\\r;!?]|\\.\\s))(?:[-*•#?\\uFFFD\\s]*)(education(?:al)?(?:\\s+(?:background|qualifications?|history|details))?|academic(?:\\s+(?:background|qualifications?|history))?|academics|qualifications|(?:key|academic|personal|technical|selected|major|mini|relevant|capstone)?\\s*projects?(?:\\s+(?:experience|portfolio|details|work))?|training(?:s)?\\s*(?:&|and|/)\\s*projects?|(?:licenses?\\s*(?:&|and)\\s*)?certifications?|certificates?|(?:professional\\s+)?certifications?|credentials?|(?:technical|interpersonal|core)?\\s*skills?(?:\\s*(?:&|and)\\s*(?:technologies|tools))?|technical\\s+competencies|core\\s+competencies|key\\s+skills?|technologies|tech\\s+stack|(?:work|professional|employment)\\s+experience|(?:work|employment)\\s+history|experience|internships?|(?:professional|executive)?\\s*summary|career\\s+objective|objective|profile|(?:key\\s+)?achievements?|academic\\s+achievements|awards?(?:\\s*&\\s*honors?)?|extracurricular(?:\\s+activities)?|co-curricular(?:\\s+activities)?|leadership(?:\\s*&\\s*activities)?)\\s*:\\s*",
            Pattern.CASE_INSENSITIVE
    );

    // Education Degree Definitions (ordered for matching)
    private static final class DegreeDefinition {
        final Pattern pattern;
        final String canonical;
        DegreeDefinition(Pattern pattern, String canonical) {
            this.pattern = pattern;
            this.canonical = canonical;
        }
    }

    private static final List<DegreeDefinition> DEGREE_DEFINITIONS = List.of(
            new DegreeDefinition(Pattern.compile("\\b(?:Ph\\.?D\\.?|Doctor of Philosophy|Doctorate)(?!\\w)", Pattern.CASE_INSENSITIVE), "Ph.D."),
            new DegreeDefinition(Pattern.compile("\\b(?:M\\.?Tech(?:nology)?|Masters?(?:'s)?\\s+of\\s+Technology)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.Tech"),
            new DegreeDefinition(Pattern.compile("\\b(?:M\\.?E\\.?|M\\.Eng\\.?|Masters?(?:'s)?\\s+of\\s+Engineering)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.E."),
            new DegreeDefinition(Pattern.compile("\\b(?:M\\.?S\\.?|Masters?(?:'s)?\\s+of\\s+Science)(?!\\w)|\\bMS\\b(?!\\s*(?:Office|Word|Excel|PowerPoint|Access|Project|Visio))", Pattern.CASE_INSENSITIVE), "M.S."),
            new DegreeDefinition(Pattern.compile("\\b(?:M\\.?Sc\\.?|Masters?(?:'s)?\\s+of\\s+Science)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.Sc"),
            new DegreeDefinition(Pattern.compile("\\b(?:MBA|M\\.B\\.A\\.?|Masters?(?:'s)?\\s+of\\s+Business\\s+Administration)(?!\\w)", Pattern.CASE_INSENSITIVE), "MBA"),
            new DegreeDefinition(Pattern.compile("\\b(?:MCA|M\\.C\\.A\\.?|Masters?(?:'s)?\\s+of\\s+Computer\\s+Applications)(?!\\w)", Pattern.CASE_INSENSITIVE), "MCA"),
            new DegreeDefinition(Pattern.compile("\\b(?:M\\.?Com\\.?|Masters?(?:'s)?\\s+of\\s+Commerce)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.Com"),
            new DegreeDefinition(Pattern.compile("\\b(?:M\\.?A\\.?|Masters?(?:'s)?\\s+of\\s+Arts)(?!\\w)", Pattern.CASE_INSENSITIVE), "M.A."),
            new DegreeDefinition(Pattern.compile("\\b(?:B\\.?Tech(?:nology)?|Bachelors?(?:'s)?\\s+of\\s+Technology)(?!\\w)", Pattern.CASE_INSENSITIVE), "B.Tech"),
            new DegreeDefinition(Pattern.compile("\\b(?:B\\.E\\.|B\\.Eng\\.?|Bachelors?(?:'s)?\\s+of\\s+Engineering)(?!\\w)|(?<!\\b(?:to|will|can|shall|must|should|would|could|may|might)\\s+)\\bBE\\b(?!\\w)(?=\\s*[,|/–—\\-(]|\\s+(?:in|from|degree|graduat)|\\s*$)", Pattern.CASE_INSENSITIVE), "B.E."),
            new DegreeDefinition(Pattern.compile("\\b(?:B\\.?S\\.?)(?!\\w)", Pattern.CASE_INSENSITIVE), "B.S."),
            new DegreeDefinition(Pattern.compile("\\b(?:B\\.?Com\\.?|Bachelors?(?:'s)?\\s+of\\s+Commerce)(?!\\w)", Pattern.CASE_INSENSITIVE), "B.Com"),
            new DegreeDefinition(Pattern.compile("\\b(?:B\\.?Sc\\.?|Bachelor(?:'s)?\\s+of\\s+Science)(?!\\w)", Pattern.CASE_INSENSITIVE), "B.Sc"),
            new DegreeDefinition(Pattern.compile("\\b(?:BCA|B\\.C\\.A\\.?|Bachelors?(?:'s)?\\s+of\\s+Computer\\s+Applications)(?!\\w)", Pattern.CASE_INSENSITIVE), "BCA"),
            new DegreeDefinition(Pattern.compile("\\b(?:BBA|B\\.B\\.A\\.?|Bachelors?(?:'s)?\\s+of\\s+Business\\s+Administration)(?!\\w)", Pattern.CASE_INSENSITIVE), "BBA"),
            new DegreeDefinition(Pattern.compile("\\b(?:B\\.?A\\.?|Bachelors?(?:'s)?\\s+of\\s+Arts)(?!\\w)", Pattern.CASE_INSENSITIVE), "B.A."),
            new DegreeDefinition(Pattern.compile("\\b(?:Diploma|Associate(?:'s)? Degree|Polytechnic\\s+Diploma)(?!\\w)", Pattern.CASE_INSENSITIVE), "Diploma"),
            new DegreeDefinition(Pattern.compile("\\b(?:Intermediate(?:\\s*\\([\\w\\s]+\\))?|Higher\\s+Secondary(?:\\s+Education)?|Class\\s+(?:XII|12(?:th)?)|12th(?:\\s+Grade)?|\\+2|HSC|Senior\\s+Secondary|Pre[- ]University|PUC)\\b", Pattern.CASE_INSENSITIVE), "Intermediate"),
            new DegreeDefinition(Pattern.compile("\\b(?:Matriculation|Secondary\\s+School(?:\\s+(?:Examination|Certificate|Diploma))?|Class\\s+(?:X|10(?:th)?)|10th(?:\\s+Grade)?|SSC|High\\s+School\\s+(?:Certificate|Diploma|Examination))\\b", Pattern.CASE_INSENSITIVE), "Matriculation")
    );

    // Precompiled Branch Patterns
    private static final Pattern CSE_PATTERN = Pattern.compile("\\b(?:Computer\\s+Science\\s+(?:&|and)?\\s*Engineering|CSE)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern CS_PATTERN = Pattern.compile("\\bComputer\\s+Science\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern IT_PATTERN = Pattern.compile("\\b(?:Information\\s+Technology|IT)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MECHANICAL_PATTERN = Pattern.compile("\\b(?:Mechanical\\s+Engineering|Mechanical)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ELECTRICAL_PATTERN = Pattern.compile("\\b(?:Electrical\\s+Engineering|Electrical\\s+and\\s+Electronics|EEE|Electrical)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ECE_PATTERN = Pattern.compile("\\b(?:Electronics\\s*(?:&|and)\\s*Communication(?:\\s+Engineering)?|ECE|Electronics)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern CIVIL_PATTERN = Pattern.compile("\\b(?:Civil\\s+Engineering|Civil)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHEMICAL_PATTERN = Pattern.compile("\\b(?:Chemical\\s+Engineering|Chemical)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern AEROSPACE_PATTERN = Pattern.compile("\\b(?:Aerospace\\s+Engineering|Aeronautical\\s+Engineering|Aerospace)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern BIOMEDICAL_PATTERN = Pattern.compile("\\b(?:Biomedical\\s+Engineering|Biomedical)\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern ACCT_FINANCE_PATTERN = Pattern.compile("\\b(?:Accounting\\s*(?:&|and)\\s*Finance|Accounting|Accountancy)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern FINANCE_PATTERN = Pattern.compile("\\bFinance\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern BUSINESS_ADMIN_PATTERN = Pattern.compile("\\b(?:Business\\s+Administration|Business\\s+Management)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MARKETING_PATTERN = Pattern.compile("\\bMarketing\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern ECONOMICS_PATTERN = Pattern.compile("\\bEconomics\\b", Pattern.CASE_INSENSITIVE);

    private static final Pattern DATA_SCIENCE_PATTERN = Pattern.compile("\\bData\\s+Science\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern AI_PATTERN = Pattern.compile("\\b(?:Artificial\\s+Intelligence|AI\\s*(?:&|and)\\s*ML)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern MATHEMATICS_PATTERN = Pattern.compile("\\b(?:Mathematics|Applied\\s+Mathematics)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern STATISTICS_PATTERN = Pattern.compile("\\b(?:Statistics|Applied\\s+Statistics)\\b", Pattern.CASE_INSENSITIVE);
    private static final Pattern SCHOOL_STREAM_PATTERN = Pattern.compile("\\b(?:MPC|PCM|PCB|Science|Commerce|Arts)\\b", Pattern.CASE_INSENSITIVE);

    // Precompiled Institution, Date, and Score Patterns
    private static final String INSTITUTION_PAREN_QUALIFIER = "\\([A-Za-z][A-Za-z0-9&'./ \\t-]{0,24}\\)";
    private static final String INSTITUTION_WORD_TOKEN = "[A-Za-z0-9&'./-]+(?:" + INSTITUTION_PAREN_QUALIFIER + ")?";
    private static final Pattern INSTITUTION_PATTERN = Pattern.compile(
            "\\b(?:IIT\\s+[A-Za-z]+|NIT\\s+[A-Za-z]+|BITS\\s+[A-Za-z]+|IIIT\\s+[A-Za-z]+|IIM\\s+[A-Za-z]+|University\\s+of\\s+[A-Za-z]+(?:\\s+[A-Za-z]+)?|"
            + INSTITUTION_WORD_TOKEN + "[ \\t]+(?:(?:" + INSTITUTION_WORD_TOKEN + "|" + INSTITUTION_PAREN_QUALIFIER + ")[ \\t]+){0,7}"
            + "(?:University|Institute(?:[ \\t]+(?:of|for)[ \\t]+[A-Za-z]+(?:\\s*(?:&|and)\\s*[A-Za-z]+)?)?|"
            + "College(?:[ \\t]+(?:of|for)[ \\t]+[A-Za-z]+(?:\\s*(?:&|and)\\s*[A-Za-z]+)?)?|Academy|Vidyalaya|Vidya\\s+(?:Mandir|Niketan|peeth)|"
            + "Convent(?:\\s+High)?(?:\\s+School)?|Polytechnic|Junior\\s+College|Degree\\s+College|"
            + "(?:Senior\\s+|Higher\\s+)?Secondary\\s+School|High\\s+School|Public\\s+School|"
            + "(?:Grammar|Model|Central|International|Techno|English\\s+Medium|Matriculation)\\s+School|School|Gurukul|Kalasala|Campus))\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INSTITUTION_CLEAN_PREFIX = Pattern.compile(
            "^(?:[-–—|,;:]+\\s*"
            + "|(?:20\\d{2}|19\\d{2})(?:\\s*[-–—]\\s*(?:20\\d{2}|19\\d{2}|Present|Current))?\\s+"
            + "|[0-9]{1,2}(?:\\.[0-9]+)?\\s*(?:%|CGPA|GPA)(?:/10(?:\\.0)?)?\\s+"
            + "|(?:CGPA|GPA|score|marks|aggregate|percentage)\\s*[:=]?\\s*[0-9]+(?:\\.[0-9]+)?%?(?:/10(?:\\.0)?)?\\s+"
            + "|(?:CGPA|GPA|score|marks|aggregate|percentage)\\s*[:=]?\\s*"
            + "|(?:from|at|in|of|degree|b\\.?e\\.?|b\\.?tech|m\\.?tech|mba|mca|ph\\.?d\\.?|engineering|science|commerce|arts|intermediate|matriculation|to)\\s+"
            + "|(?:school|college|institution|institute|university)\\s*[:\\-–—]\\s*)",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INSTITUTION_CONTINUATION_LINE = Pattern.compile(
            "^(?:(?:&|and|of|for)\\s+[A-Za-z]+|(?:University|Institute|College|Academy|Vidyalaya|Convent|Polytechnic|Junior\\s+College|Jr\\.?\\s+College|Degree\\s+College|(?:Senior\\s+|Higher\\s+)?Secondary\\s+School|High\\s+School|Public\\s+School|School|Campus)\\b).*$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EDUCATION_METADATA_LINE = Pattern.compile(
            "^(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\s]*)(?:location|address|city|state|country|honors?|awards?|activities|coursework|relevant\\s+coursework|subjects?|electives?|achievements?|description|notes?|grade|score|cgpa|gpa|percentage|marks|board)\\s*[:\\-–—]",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern INSTITUTION_PROSE_EXCLUSION = Pattern.compile(
            "\\b(?:advanced|cleared|participated|winner|finalist|prize|award|honors?|dean'?s\\s+list|hackathon|olympiad|scholarship|built|developed|implemented|trained|achieved|attended|cricket|football|club|team|member|captain|secretary|president|volunteer|camp|relevant\\s+coursework|coursework|courses?|subjects?|electives?|gpa|cgpa|percentage|marks)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern EXAM_BOARD_PATTERN = Pattern.compile(
            "^(?:cbse|icse|isc|ib|igcse|ssc|hsc|nios|state(?:\\s+of\\s+[a-z\\s]+)?|central|indian|national|board\\s+of\\s+[a-z\\s]+|[a-z]+\\s+state|secondary|higher\\s+secondary|intermediate)(?:\\s+(?:education|secondary|higher\\s+secondary|intermediate|school))?(?:\\s+board)?$",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern JUNIOR_COLLEGE_PATTERN = Pattern.compile(
            "\\b(?:junior\\s+college|jr\\.?\\s+college)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern HIGH_SCHOOL_ONLY_PATTERN = Pattern.compile(
            "\\b(?:high\\s+school|secondary\\s+school)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern SCHOOL_LEVEL_INSTITUTION_PATTERN = Pattern.compile(
            "\\b(?:high\\s+school|public\\s+school|secondary\\s+school|higher\\s+secondary\\s+school|senior\\s+secondary\\s+school|english\\s+medium\\s+school|grammar\\s+school|model\\s+school|central\\s+school|techno\\s+school|vidyalaya|convent|junior\\s+college|jr\\.?\\s+college|school)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern COLLEGE_LEVEL_INSTITUTION_PATTERN = Pattern.compile(
            "\\b(?:university|iit\\s+[a-z]+|nit\\s+[a-z]+|iiit\\s+[a-z]+|bits\\s+[a-z]+|iim\\s+[a-z]+|institute\\s+of\\s+(?:technology|engineering|management|science)|college\\s+of\\s+(?:engineering|technology|commerce|science|arts|management)|degree\\s+college|polytechnic)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern YEAR_RANGE_PATTERN = Pattern.compile(
            "\\b(20\\d{2}\\s*[-–—]\\s*(?:20\\d{2}|Present|Current)|19\\d{2}\\s*[-–—]\\s*(?:20\\d{2}|19\\d{2}))\\b"
    );
    private static final Pattern SINGLE_YEAR_PATTERN = Pattern.compile(
            "\\b(19\\d{2}|20\\d{2})\\b"
    );

    private static final Pattern CGPA_PATTERN = Pattern.compile(
            "\\b(?:(?:CGPA|GPA)\\s*[:=]?\\s*([0-9]+(?:\\.[0-9]+)?(?:\\s*/\\s*10(?:\\.0)?)?)|([0-9]+(?:\\.[0-9]+)?(?:\\s*/\\s*10(?:\\.0)?)?)\\s*(?:CGPA|GPA))\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern PERCENT_PATTERN = Pattern.compile(
            "\\b((?:100|[0-9]{1,2})(?:\\.[0-9]+)?\\s*%)"
    );
    private static final Pattern SCORE_LABEL_PATTERN = Pattern.compile(
            "\\b(?:score|marks|aggregate|percentage)\\s*[:=]?\\s*([0-9]{2}(?:\\.[0-9]+)?%?|[0-9]\\.[0-9]+(?:/10)?)\\b",
            Pattern.CASE_INSENSITIVE
    );
    private static final Pattern DATE_METADATA_PATTERN = Pattern.compile(
            "^(?:\\(?\\s*(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+\\d{2,4}\\s*\\)?|\\(?\\s*(?:19|20)\\d{2}\\s*(?:[-–—]\\s*(?:(?:19|20)\\d{2}|Present|Current))?\\s*\\)?)$",
            Pattern.CASE_INSENSITIVE
    );

    // Canonical Certification Database
    public static final List<String> CERTIFICATION_DATABASE = List.of(
            "Java Programming",
            "Python Programming",
            "Generative AI",
            "AWS",
            "Azure",
            "Google Cloud",
            "Machine Learning",
            "Data Science"
    );

    // Project Keywords
    public static final List<String> PROJECT_KEYWORDS = List.of(
            "project",
            "projects",
            "academic project",
            "personal project",
            "mini project",
            "major project"
    );

    private static final Pattern ACHIEVEMENT_CERT_FILTER = Pattern.compile(
            "(?i)\\b(?:1st|2nd|3rd|first|second|third|winner|runner[- ]?up|finalist|semi[- ]?finalist|hackathon|science\\s+fair|olympiad|scholarship|dean'?s\\s+list|topper|awards?|honors?|merit|gold\\s+medal|silver\\s+medal|bronze\\s+medal|trophy|championship|competition|contest|inter[- ]college|intra[- ]college|cultural|sports|captain|volunteer)\\b"
    );

    private static final Pattern CERT_DESCRIPTION_LINE_PREFIX = Pattern.compile(
            "(?i)^(?:learned|covering|covered|demonstrated|demonstrates|gained|hands[- ]on|utilized|studied|trained\\s+in|focused\\s+on|topics\\s+include|understanding\\s+of|knowledge\\s+of|credential\\s+id|license\\s+id|verification|expires?|issued\\s+by|valid\\s+through|valid\\s+from|skills?\\s*:|grade\\s*:|score\\s*:)\\b"
    );

    private static class SectionHeaderMatch {
        final int startIndex;
        final int endIndex;
        final String sectionType;
        final boolean sublabelCandidate;

        SectionHeaderMatch(int startIndex, int endIndex, String sectionType) {
            this(startIndex, endIndex, sectionType, false);
        }

        SectionHeaderMatch(int startIndex, int endIndex, String sectionType, boolean sublabelCandidate) {
            this.startIndex = startIndex;
            this.endIndex = endIndex;
            this.sectionType = sectionType;
            this.sublabelCandidate = sublabelCandidate;
        }
    }

    private static final Pattern PROJECT_INLINE_SKILL_SUBLABEL_PATTERN = Pattern.compile(
            "^[-#*•·▪●?\\uFFFD\\d.)\\s]*(?:tech\\s+stack|technologies|tools?(?:\\s*(?:&|and|/)\\s*technologies)?)\\s*:\\s*$",
            Pattern.CASE_INSENSITIVE
    );

    public Map<String, String> segmentSections(String text) {
        if (text == null || text.isBlank()) {
            return java.util.Collections.emptyMap();
        }

        List<SectionHeaderMatch> matches = new ArrayList<>();

        // 1. Line-by-line heading detection
        Matcher lineMatcher = Pattern.compile("(?m)^.*$").matcher(text);
        while (lineMatcher.find()) {
            String line = lineMatcher.group();
            String trimmed = line.trim();
            if (trimmed.length() >= 2 && trimmed.length() <= 60) {
                String sectionType = matchLineHeading(trimmed);
                if (sectionType != null) {
                    boolean sublabel = SECTION_SKILLS.equals(sectionType)
                            && PROJECT_INLINE_SKILL_SUBLABEL_PATTERN.matcher(trimmed).matches();
                    matches.add(new SectionHeaderMatch(lineMatcher.start(), lineMatcher.end(), sectionType, sublabel));
                }
            }
        }

        // 2. Inline heading detection (e.g. "Education: B.Tech ... Certifications: AWS ...")
        Matcher inlineMatcher = INLINE_HEADING_PATTERN.matcher(text);
        while (inlineMatcher.find()) {
            String rawHeading = inlineMatcher.group(1);
            String sectionType = mapHeadingToSection(rawHeading);
            if (sectionType != null) {
                boolean sublabel = SECTION_SKILLS.equals(sectionType)
                        && isInlineSkillSublabel(rawHeading);
                matches.add(new SectionHeaderMatch(inlineMatcher.start(), inlineMatcher.end(), sectionType, sublabel));
            }
        }

        if (matches.isEmpty()) {
            return java.util.Collections.emptyMap();
        }

        // 3. Sort by startIndex and eliminate overlapping matches
        matches.sort(java.util.Comparator.comparingInt(m -> m.startIndex));
        List<SectionHeaderMatch> distinctMatches = new ArrayList<>();
        int lastEnd = -1;
        for (SectionHeaderMatch m : matches) {
            if (m.startIndex >= lastEnd) {
                distinctMatches.add(m);
                lastEnd = m.endIndex;
            }
        }

        // 3b. Preserve inline Tech Stack:/Technologies:/Tools: sublabels inside PROJECTS or EXPERIENCE
        // so they never prematurely switch section state to SECTION_SKILLS.
        List<SectionHeaderMatch> resolvedMatches = new ArrayList<>(distinctMatches.size());
        String activeSection = null;
        for (SectionHeaderMatch m : distinctMatches) {
            if (m.sublabelCandidate
                    && (SECTION_PROJECTS.equals(activeSection) || SECTION_EXPERIENCE.equals(activeSection))) {
                continue;
            }
            resolvedMatches.add(m);
            activeSection = m.sectionType;
        }
        distinctMatches = resolvedMatches;

        // 4. Slice text into sections
        Map<String, String> sections = new java.util.LinkedHashMap<>();

        // Header / Preamble
        if (distinctMatches.get(0).startIndex > 0) {
            String headerText = text.substring(0, distinctMatches.get(0).startIndex).trim();
            if (!headerText.isEmpty()) {
                sections.put(SECTION_HEADER, headerText);
            }
        }

        for (int i = 0; i < distinctMatches.size(); i++) {
            SectionHeaderMatch current = distinctMatches.get(i);
            int contentStart = current.endIndex;
            int contentEnd = (i + 1 < distinctMatches.size()) ? distinctMatches.get(i + 1).startIndex : text.length();

            if (contentStart <= contentEnd) {
                String content = text.substring(contentStart, contentEnd).trim();
                sections.merge(current.sectionType, content, (existing, additional) ->
                        existing.isEmpty() ? additional : (additional.isEmpty() ? existing : existing + "\n\n" + additional)
                );
            }
        }

        return sections;
    }

    public boolean hasRecognizedSections(Map<String, String> sections) {
        if (sections == null || sections.isEmpty()) {
            return false;
        }
        for (String key : sections.keySet()) {
            if (!SECTION_HEADER.equals(key) && !SECTION_OTHER.equals(key)) {
                return true;
            }
        }
        return false;
    }

    private String matchLineHeading(String line) {
        if (EDUCATION_HEADING_LINE.matcher(line).matches()) return SECTION_EDUCATION;
        if (PROJECTS_HEADING_LINE.matcher(line).matches()) return SECTION_PROJECTS;
        if (CERTIFICATIONS_HEADING_LINE.matcher(line).matches()) return SECTION_CERTIFICATIONS;
        if (SKILLS_HEADING_LINE.matcher(line).matches()) return SECTION_SKILLS;
        if (EXPERIENCE_HEADING_LINE.matcher(line).matches()) return SECTION_EXPERIENCE;
        if (SUMMARY_HEADING_LINE.matcher(line).matches()) return SECTION_SUMMARY;
        if (OTHER_HEADING_LINE.matcher(line).matches()) return SECTION_OTHER;
        return null;
    }

    private boolean isInlineSkillSublabel(String rawHeading) {
        if (rawHeading == null) {
            return false;
        }
        String lower = rawHeading.trim().toLowerCase();
        return lower.equals("tech stack")
                || lower.equals("technologies")
                || lower.equals("technology")
                || lower.equals("tools")
                || lower.equals("tool")
                || lower.equals("tools & technologies")
                || lower.equals("tools and technologies")
                || lower.equals("tools/technologies");
    }

    private String mapHeadingToSection(String rawHeading) {
        if (rawHeading == null) return null;
        String lower = rawHeading.toLowerCase().trim();
        if (lower.contains("achievement") || lower.contains("award") || lower.contains("honor")
                || lower.contains("extracurricular") || lower.contains("co-curricular")
                || lower.contains("leadership") || lower.contains("publication")
                || lower.contains("interest") || lower.contains("hobby") || lower.contains("hobbies")
                || lower.contains("language") || lower.contains("reference") || lower.contains("volunteer")
                || lower.contains("activity") || lower.contains("activities")) {
            return SECTION_OTHER;
        }
        if (lower.contains("education") || lower.contains("academic") || lower.contains("qualification")) {
            return SECTION_EDUCATION;
        }
        if (lower.contains("project")) {
            return SECTION_PROJECTS;
        }
        if (lower.contains("certif") || lower.contains("credential") || lower.contains("license") || lower.contains("certificate")) {
            return SECTION_CERTIFICATIONS;
        }
        if (lower.contains("skill") || lower.contains("technolog") || lower.contains("competenc") || lower.contains("tech stack")) {
            return SECTION_SKILLS;
        }
        if (lower.contains("experience") || lower.contains("internship") || lower.contains("history")) {
            return SECTION_EXPERIENCE;
        }
        if (lower.contains("summary") || lower.contains("objective") || lower.contains("profile")) {
            return SECTION_SUMMARY;
        }
        return SECTION_OTHER;
    }

    public ResumeSummaryDto parseResumeSections(String text) {
        List<String> education = extractEducation(text);
        List<String> certifications = extractCertifications(text);
        List<String> projects = extractProjects(text);
        return new ResumeSummaryDto(education, projects, certifications);
    }

    private static class QualificationMatch {
        final int startIndex;
        final int endIndex;
        final String canonicalDegree;

        QualificationMatch(int startIndex, int endIndex, String canonicalDegree) {
            this.startIndex = startIndex;
            this.endIndex = endIndex;
            this.canonicalDegree = canonicalDegree;
        }
    }

    public List<String> extractEducation(String text) {
        List<String> detectedEducation = new ArrayList<>();
        if (text == null || text.isBlank()) {
            return Collections.emptyList();
        }

        Map<String, String> sections = segmentSections(text);
        String educationText;
        if (sections.containsKey(SECTION_EDUCATION)) {
            educationText = sections.get(SECTION_EDUCATION);
        } else if (!hasRecognizedSections(sections)) {
            educationText = text;
        } else {
            // Structured resume without an EDUCATION section
            return Collections.emptyList();
        }

        if (educationText == null || educationText.isBlank()) {
            return Collections.emptyList();
        }

        // Find all degree / qualification matches in education text
        List<QualificationMatch> matches = new ArrayList<>();
        for (DegreeDefinition def : DEGREE_DEFINITIONS) {
            Matcher matcher = def.pattern.matcher(educationText);
            while (matcher.find()) {
                matches.add(new QualificationMatch(matcher.start(), matcher.end(), def.canonical));
            }
        }

        // Sort by start position and eliminate overlapping or redundant same-line/parenthesized matches
        matches.sort(java.util.Comparator.comparingInt(m -> m.startIndex));
        List<QualificationMatch> distinctMatches = new ArrayList<>();
        int lastEnd = -1;
        int lastLineStart = -1;
        QualificationMatch lastKept = null;

        for (QualificationMatch m : matches) {
            if (m.startIndex < lastEnd) {
                continue;
            }

            // Find line bounds for current match
            int lineStart = educationText.lastIndexOf('\n', m.startIndex);
            lineStart = (lineStart == -1) ? 0 : lineStart + 1;
            int lineEnd = educationText.indexOf('\n', m.endIndex);
            lineEnd = (lineEnd == -1) ? educationText.length() : lineEnd;
            String lineText = educationText.substring(lineStart, lineEnd);

            // Check if this match is inside parentheses on the same line
            int relStart = m.startIndex - lineStart;
            int relEnd = m.endIndex - lineStart;
            int openParen = lineText.lastIndexOf('(', relStart);
            int closeParen = lineText.indexOf(')', relEnd);
            boolean insideParens = (openParen != -1 && closeParen != -1 && openParen < relStart && closeParen >= relEnd);

            if (lastKept != null && lineStart == lastLineStart) {
                // If on the same line as previous match and inside parentheses, or shares same canonical degree, skip
                if (insideParens || lastKept.canonicalDegree.equalsIgnoreCase(m.canonicalDegree)) {
                    continue;
                }
            }

            distinctMatches.add(m);
            lastEnd = m.endIndex;
            lastLineStart = lineStart;
            lastKept = m;
        }

        if (!distinctMatches.isEmpty()) {
            int n = distinctMatches.size();
            int[] chunkStarts = new int[n];
            int[] chunkEnds = new int[n];

            // Record 0 begins at 0 (to include any institution line preceding the first degree)
            chunkStarts[0] = 0;

            for (int i = 0; i < n - 1; i++) {
                QualificationMatch curMatch = distinctMatches.get(i);
                QualificationMatch nextMatch = distinctMatches.get(i + 1);

                // Find start/end of line containing nextMatch
                int nextLineStart = educationText.lastIndexOf('\n', nextMatch.startIndex);
                nextLineStart = (nextLineStart == -1) ? 0 : nextLineStart + 1;
                int nextLineEnd = educationText.indexOf('\n', nextMatch.endIndex);
                nextLineEnd = (nextLineEnd == -1) ? educationText.length() : nextLineEnd;
                String nextLineText = educationText.substring(nextLineStart, nextLineEnd);
                boolean nextLineHasInstitution = containsInstitutionPattern(nextLineText);

                int splitEnd = nextLineStart;
                int splitNextStart = nextLineStart;
                int curLineEnd = educationText.indexOf('\n', curMatch.endIndex);
                curLineEnd = (curLineEnd == -1) ? educationText.length() : curLineEnd;

                String headText = educationText.substring(chunkStarts[i], curLineEnd);
                boolean chunkHasInstitution = containsInstitutionPattern(headText);
                String betweenText = (curLineEnd != -1 && curLineEnd < nextLineStart)
                        ? educationText.substring(curLineEnd, nextLineStart)
                        : "";
                boolean hasSeparatorBetween = hasBlankOrSeparatorLine(betweenText);

                // Scan lines between curMatch line and nextLineStart
                int curPos = curLineEnd;
                if (curPos != -1 && curPos < nextLineStart) {
                    curPos++; // move to start of next line
                    int prevFragmentStart = -1;
                    while (curPos < nextLineStart) {
                        int nextNl = educationText.indexOf('\n', curPos);
                        int lineEnd = (nextNl == -1 || nextNl > nextLineStart) ? nextLineStart : nextNl;
                        String line = educationText.substring(curPos, lineEnd).trim();

                        if (line.isEmpty() || line.matches("^[-=_*•·\\s]{3,}$")) {
                            // Blank or explicit separator line encountered. If following non-empty line
                            // has an institution, split at that institution line so it attaches to record i + 1.
                            splitEnd = curPos;
                            splitNextStart = curPos;
                            int checkPos = (nextNl == -1) ? nextLineStart : nextNl + 1;
                            while (checkPos < nextLineStart) {
                                int checkNextNl = educationText.indexOf('\n', checkPos);
                                int checkLineEnd = (checkNextNl == -1 || checkNextNl > nextLineStart) ? nextLineStart : checkNextNl;
                                String followingLine = educationText.substring(checkPos, checkLineEnd).trim();
                                if (!followingLine.isEmpty()) {
                                    if (containsInstitutionPattern(followingLine)) {
                                        splitNextStart = checkPos;
                                    }
                                    break;
                                }
                                if (checkNextNl == -1) break;
                                checkPos = checkNextNl + 1;
                            }
                            break;
                        } else {
                            boolean isMetadataLine = EDUCATION_METADATA_LINE.matcher(line).find();
                            boolean isBoardOnly = isExamBoard(line);
                            boolean lineHasProse = INSTITUTION_PROSE_EXCLUSION.matcher(line).find();
                            boolean lineHasInstitution = !isMetadataLine && !isBoardOnly && !lineHasProse && containsInstitutionPattern(line);
                            boolean completesWrappedInstitution = prevFragmentStart != -1
                                    && !isMetadataLine
                                    && !isBoardOnly
                                    && !lineHasProse
                                    && INSTITUTION_CONTINUATION_LINE.matcher(line).matches()
                                    && !hasDegreeName(line)
                                    && detectYearInChunk(line) == null
                                    && detectScoreInChunk(line) == null;

                            if (lineHasInstitution || completesWrappedInstitution) {
                                String candidateText = (prevFragmentStart != -1)
                                        ? educationText.substring(prevFragmentStart, lineEnd).replaceAll("\\s+", " ").trim()
                                        : line;
                                boolean betterFitsNext = !chunkHasInstitution
                                        && institutionBetterFitsNextDegree(candidateText, curMatch.canonicalDegree, nextMatch.canonicalDegree);
                                boolean matchesOnlyCurrent = !chunkHasInstitution
                                        && institutionMatchesOnlyCurrentDegree(candidateText, curMatch.canonicalDegree, nextMatch.canonicalDegree);
                                boolean ambiguousSameLevel = !chunkHasInstitution
                                        && !nextLineHasInstitution
                                        && !hasSeparatorBetween
                                        && !betterFitsNext
                                        && !matchesOnlyCurrent
                                        && isSameEducationLevel(curMatch.canonicalDegree, nextMatch.canonicalDegree);

                                if (chunkHasInstitution || betterFitsNext) {
                                    int boundary = (prevFragmentStart != -1) ? prevFragmentStart : curPos;
                                    splitEnd = boundary;
                                    splitNextStart = boundary;
                                    break;
                                } else if (ambiguousSameLevel) {
                                    // Ambiguous between two consecutive same-level records with no separator:
                                    // exclude the intervening institution line from BOTH records rather than guessing.
                                    splitEnd = (prevFragmentStart != -1) ? prevFragmentStart : curPos;
                                    splitNextStart = (nextNl == -1 || nextNl >= nextLineStart) ? nextLineStart : nextNl + 1;
                                    break;
                                } else {
                                    // Chunk i didn't have an institution; this line is unambiguously its institution
                                    chunkHasInstitution = true;
                                    prevFragmentStart = -1;
                                }
                            } else if (!isMetadataLine
                                    && !isBoardOnly
                                    && !lineHasProse
                                    && !hasDegreeName(line)
                                    && detectYearInChunk(line) == null
                                    && detectScoreInChunk(line) == null
                                    && !line.contains(":")) {
                                if (prevFragmentStart == -1) {
                                    prevFragmentStart = curPos;
                                }
                            } else {
                                prevFragmentStart = -1;
                            }
                        }

                        if (nextNl == -1) break;
                        curPos = nextNl + 1;
                    }
                }

                chunkEnds[i] = splitEnd;
                chunkStarts[i + 1] = splitNextStart;
            }
            chunkEnds[n - 1] = educationText.length();

            // Extract each education record from its respective chunk
            for (int i = 0; i < n; i++) {
                QualificationMatch current = distinctMatches.get(i);
                String chunk = educationText.substring(chunkStarts[i], chunkEnds[i]).trim();

                String degree = current.canonicalDegree;
                String branch = detectBranchInChunk(chunk, degree);
                String institution = detectInstitutionInChunk(chunk);
                String year = detectYearInChunk(chunk);
                String score = detectScoreInChunk(chunk);

                StringBuilder entry = new StringBuilder(degree);
                if (branch != null && !degree.equalsIgnoreCase(branch)) {
                    entry.append(" in ").append(branch);
                }
                if (institution != null) {
                    entry.append(", ").append(institution);
                }
                if (year != null) {
                    entry.append(" (").append(year).append(")");
                }
                if (score != null) {
                    entry.append(" - ").append(score);
                }

                String fullEntry = entry.toString();
                if (!detectedEducation.contains(fullEntry)) {
                    detectedEducation.add(fullEntry);
                }
            }
        } else {
            // Fallback for unstructured snippet with no recognized degree name
            String branch = detectBranchInChunk(educationText, null);
            String institution = detectInstitutionInChunk(educationText);
            String year = detectYearInChunk(educationText);

            if (branch != null) {
                StringBuilder entry = new StringBuilder(branch);
                if (institution != null) entry.append(", ").append(institution);
                if (year != null) entry.append(" (").append(year).append(")");
                detectedEducation.add(entry.toString());
            } else if (institution != null) {
                StringBuilder entry = new StringBuilder(institution);
                if (year != null) entry.append(" (").append(year).append(")");
                detectedEducation.add(entry.toString());
            }
        }

        List<String> finalEducation = new ArrayList<>();
        for (String entry : detectedEducation) {
            boolean isBareDegree = false;
            for (DegreeDefinition def : DEGREE_DEFINITIONS) {
                if (entry.equalsIgnoreCase(def.canonical)) {
                    isBareDegree = true;
                    boolean hasDetailed = detectedEducation.stream().anyMatch(other ->
                            !other.equalsIgnoreCase(entry) && other.startsWith(def.canonical)
                    );
                    if (hasDetailed) {
                        break;
                    }
                    isBareDegree = false;
                }
            }
            if (!isBareDegree) {
                finalEducation.add(entry);
            }
        }

        return finalEducation;
    }

    private String detectBranchInChunk(String text, String degree) {
        // Engineering branches
        if (CSE_PATTERN.matcher(text).find()) {
            return "Computer Science Engineering";
        }
        if (CS_PATTERN.matcher(text).find()) {
            return "Computer Science";
        }
        if (IT_PATTERN.matcher(text).find()) {
            return "Information Technology";
        }
        if (MECHANICAL_PATTERN.matcher(text).find()) {
            return "Mechanical Engineering";
        }
        if (ELECTRICAL_PATTERN.matcher(text).find()) {
            return "Electrical Engineering";
        }
        if (ECE_PATTERN.matcher(text).find()) {
            return "Electronics & Communication Engineering";
        }
        if (CIVIL_PATTERN.matcher(text).find()) {
            return "Civil Engineering";
        }
        if (CHEMICAL_PATTERN.matcher(text).find()) {
            return "Chemical Engineering";
        }
        if (AEROSPACE_PATTERN.matcher(text).find()) {
            return "Aerospace Engineering";
        }
        if (BIOMEDICAL_PATTERN.matcher(text).find()) {
            return "Biomedical Engineering";
        }

        // Commerce & Management branches
        if (ACCT_FINANCE_PATTERN.matcher(text).find()) {
            return "Accounting & Finance";
        }
        if (FINANCE_PATTERN.matcher(text).find()) {
            return "Finance";
        }
        if (BUSINESS_ADMIN_PATTERN.matcher(text).find()) {
            return "Business Administration";
        }
        if (MARKETING_PATTERN.matcher(text).find()) {
            return "Marketing";
        }
        if (ECONOMICS_PATTERN.matcher(text).find()) {
            return "Economics";
        }

        // Science & Tech branches
        if (DATA_SCIENCE_PATTERN.matcher(text).find()) {
            return "Data Science";
        }
        if (AI_PATTERN.matcher(text).find()) {
            return "Artificial Intelligence";
        }
        if (MATHEMATICS_PATTERN.matcher(text).find()) {
            return "Mathematics";
        }
        if (STATISTICS_PATTERN.matcher(text).find()) {
            return "Statistics";
        }

        // School Streams (for Intermediate / High School)
        if (degree != null && (degree.equals("Intermediate") || degree.equals("Matriculation"))) {
            Matcher streamMatcher = SCHOOL_STREAM_PATTERN.matcher(text);
            if (streamMatcher.find()) {
                return streamMatcher.group().toUpperCase();
            }
        }

        return null;
    }

    private boolean hasDegreeName(String line) {
        if (line == null || line.isBlank()) return false;
        for (DegreeDefinition def : DEGREE_DEFINITIONS) {
            if (def.pattern.matcher(line).find()) {
                return true;
            }
        }
        return false;
    }

    private boolean containsInstitutionPattern(String text) {
        if (text == null || text.isBlank()) return false;
        return INSTITUTION_PATTERN.matcher(text).find();
    }

    private boolean isSchoolLevelDegree(String degree) {
        return "Intermediate".equals(degree) || "Matriculation".equals(degree);
    }

    private boolean isCollegeLevelDegree(String degree) {
        return degree != null && !isSchoolLevelDegree(degree) && !"Diploma".equals(degree);
    }

    private boolean hasBlankOrSeparatorLine(String text) {
        if (text == null || text.isEmpty()) {
            return false;
        }
        String[] lines = text.split("\\r?\\n", -1);
        // Check strictly interior lines between the current degree line and next degree line
        for (int i = 1; i < lines.length - 1; i++) {
            String trimmed = lines[i].trim();
            if (trimmed.isEmpty() || trimmed.matches("^[-=_*•·\\s]{3,}$")) {
                return true;
            }
        }
        return false;
    }

    private boolean isSameEducationLevel(String curDegree, String nextDegree) {
        if (curDegree == null || nextDegree == null) {
            return false;
        }
        if (curDegree.equalsIgnoreCase(nextDegree)) {
            return true;
        }
        return (isSchoolLevelDegree(curDegree) && isSchoolLevelDegree(nextDegree))
                || (isCollegeLevelDegree(curDegree) && isCollegeLevelDegree(nextDegree));
    }

    private boolean institutionMatchesOnlyCurrentDegree(String institutionLine, String curDegree, String nextDegree) {
        if (institutionLine == null || curDegree == null || nextDegree == null) {
            return false;
        }
        if ("Intermediate".equals(curDegree) && "Matriculation".equals(nextDegree)
                && JUNIOR_COLLEGE_PATTERN.matcher(institutionLine).find()) {
            return true;
        }
        return false;
    }

    private boolean institutionBetterFitsNextDegree(String institutionLine, String curDegree, String nextDegree) {
        if (institutionLine == null || curDegree == null || nextDegree == null) {
            return false;
        }
        boolean lineIsSchool = SCHOOL_LEVEL_INSTITUTION_PATTERN.matcher(institutionLine).find()
                && !COLLEGE_LEVEL_INSTITUTION_PATTERN.matcher(institutionLine).find();
        boolean lineIsCollege = COLLEGE_LEVEL_INSTITUTION_PATTERN.matcher(institutionLine).find();

        if (isCollegeLevelDegree(curDegree) && isSchoolLevelDegree(nextDegree) && lineIsSchool) {
            return true;
        }
        if (isSchoolLevelDegree(curDegree) && isCollegeLevelDegree(nextDegree) && lineIsCollege) {
            return true;
        }
        if ("Intermediate".equals(curDegree) && "Matriculation".equals(nextDegree)
                && HIGH_SCHOOL_ONLY_PATTERN.matcher(institutionLine).find()
                && !JUNIOR_COLLEGE_PATTERN.matcher(institutionLine).find()) {
            return true;
        }
        return false;
    }

    private boolean isExamBoard(String text) {
        if (text == null || text.isBlank()) {
            return false;
        }
        String trimmed = text.replaceAll("\\s+", " ").replaceAll("[,.;:|\\-–—]+$", "").trim();
        return EXAM_BOARD_PATTERN.matcher(trimmed).matches();
    }

    private String unwrapChunkForInstitution(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }
        String[] lines = text.split("\\r?\\n");
        if (lines.length <= 1) {
            return text;
        }

        StringBuilder unwrapped = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (line.isEmpty()) continue;

            // 1. If line contains delimiter like '|' or ' - ', check if the part after delimiter wraps to the next line
            int pipeIdx = line.indexOf('|');
            if (pipeIdx != -1 && i + 1 < lines.length) {
                String afterPipe = line.substring(pipeIdx + 1).trim();
                String nextLine = lines[i + 1].trim();
                if (!afterPipe.isEmpty() && detectYearInChunk(afterPipe) == null && detectScoreInChunk(afterPipe) == null
                        && !EDUCATION_METADATA_LINE.matcher(nextLine).find()
                        && !INSTITUTION_PROSE_EXCLUSION.matcher(nextLine).find()
                        && !isExamBoard(nextLine)
                        && !hasDegreeName(nextLine) && detectYearInChunk(nextLine) == null && detectScoreInChunk(nextLine) == null) {
                    if (containsInstitutionPattern(nextLine) || nextLine.matches("(?i)^[A-Za-z0-9&'.,\\s]*(?:University|Institute|College|Academy|School|High\\s+School).*")) {
                        unwrapped.append(line, 0, pipeIdx + 1).append(" ")
                                .append(afterPipe).append(" ")
                                .append(nextLine).append("\n");
                        i++; // skip nextLine since it was merged
                        continue;
                    }
                }
            }

            // 2. Check if current line has institution keyword, and next line starts with continuation e.g. '& Science', 'of Technology'
            if (i + 1 < lines.length) {
                String nextLine = lines[i + 1].trim();
                if (!EDUCATION_METADATA_LINE.matcher(line).find()
                        && !EDUCATION_METADATA_LINE.matcher(nextLine).find()
                        && !INSTITUTION_PROSE_EXCLUSION.matcher(nextLine).find()
                        && nextLine.matches("(?i)^(?:&|and|of|for)\\s+[A-Za-z]+.*")
                        && (containsInstitutionPattern(line) || line.matches("(?i).*\\b(?:Institute|College|University|School|Academy|Vidyalaya)\\b.*"))) {
                    unwrapped.append(line).append(" ").append(nextLine).append("\n");
                    i++;
                    continue;
                }
            }

            // 3. Check if current line is an institution name fragment and next line completes it
            if (i + 1 < lines.length) {
                String nextLine = lines[i + 1].trim();
                if (!EDUCATION_METADATA_LINE.matcher(line).find()
                        && !EDUCATION_METADATA_LINE.matcher(nextLine).find()
                        && !line.contains(":")
                        && !hasDegreeName(line) && detectYearInChunk(line) == null && detectScoreInChunk(line) == null
                        && !INSTITUTION_PROSE_EXCLUSION.matcher(line).find()
                        && !INSTITUTION_PROSE_EXCLUSION.matcher(nextLine).find()
                        && !isExamBoard(line) && !isExamBoard(nextLine)
                        && (containsInstitutionPattern(nextLine) || INSTITUTION_CONTINUATION_LINE.matcher(nextLine).matches())
                        && !hasDegreeName(nextLine) && detectYearInChunk(nextLine) == null && detectScoreInChunk(nextLine) == null) {
                    unwrapped.append(line).append(" ").append(nextLine).append("\n");
                    i++;
                    continue;
                }
            }

            unwrapped.append(line).append("\n");
        }
        return unwrapped.toString();
    }

    private String detectInstitutionInChunk(String text) {
        String unwrapped = unwrapChunkForInstitution(text);
        Matcher matcher = INSTITUTION_PATTERN.matcher(unwrapped);
        while (matcher.find()) {
            String inst = matcher.group().replaceAll("\\s+", " ").trim();

            int matchEnd = matcher.end();
            if (matchEnd < unwrapped.length()) {
                String remaining = unwrapped.substring(matchEnd);
                Matcher contMatcher = Pattern.compile("^(?:\\s*(?:&|and)\\s*(?:Science|Technology|Management|Research|Humanities|Commerce|Arts))\\b", Pattern.CASE_INSENSITIVE).matcher(remaining);
                if (contMatcher.find()) {
                    inst = inst + " " + contMatcher.group().trim();
                }
            }

            while (INSTITUTION_CLEAN_PREFIX.matcher(inst).find()) {
                inst = INSTITUTION_CLEAN_PREFIX.matcher(inst).replaceFirst("").trim();
            }
            if (inst.length() >= 4
                    && !isGenericInstitutionWord(inst)
                    && !isExamBoard(inst)
                    && !EDUCATION_METADATA_LINE.matcher(inst).find()
                    && !INSTITUTION_PROSE_EXCLUSION.matcher(inst).find()) {
                return inst;
            }
        }

        // Fallback for non-standard school / institution lines in chunk
        for (String rawLine : unwrapped.split("\\r?\\n")) {
            String line = rawLine.trim();
            if (line.isEmpty() || line.length() < 4 || line.length() > 100) continue;
            if (hasDegreeName(line)) continue;
            if (EDUCATION_METADATA_LINE.matcher(line).find()) continue;
            if (detectYearInChunk(line) != null && (line.length() < 12 || line.matches("(?i)^[0-9\\s–—/-]+$"))) continue;
            if (detectScoreInChunk(line) != null && (line.length() < 12 || line.matches("(?i)^[0-9.%\\s–—/:=a-z]+$"))) continue;

            // Check if explicitly labelled (e.g. "School: St. Ann's" or "Institution: XYZ")
            Matcher labelMatcher = Pattern.compile("(?i)^(?:institution|institute|school|college|university)\\s*[:\\-–—]\\s*(.+)$").matcher(line);
            if (labelMatcher.matches()) {
                String inst = labelMatcher.group(1).trim();
                while (INSTITUTION_CLEAN_PREFIX.matcher(inst).find()) {
                    inst = INSTITUTION_CLEAN_PREFIX.matcher(inst).replaceFirst("").trim();
                }
                if (inst.length() >= 4
                        && !isGenericInstitutionWord(inst)
                        && !isExamBoard(inst)
                        && !INSTITUTION_PROSE_EXCLUSION.matcher(inst).find()) {
                    return inst;
                }
            }

            // Check if line looks like an institution name (guard against ordinary prose and exam boards)
            if (!INSTITUTION_PROSE_EXCLUSION.matcher(line).find()
                    && !isExamBoard(line)
                    && (line.matches("(?i).*(?:school|college|institute|university|vidyalaya|academy|convent|polytechnic|kalasala|campus).*")
                    || line.matches("(?i)^(?:st\\.?|saint|sri|shri|smt\\.?|govt\\.?|government|kendriya|adarsh|delhi\\s+public|dav|dps)\\s+.+"))) {
                String cleaned = line.replaceAll("(?i)\\s*\\(?\\b(?:20\\d{2}|19\\d{2})\\b.*", "").replaceAll("(?i)\\s*[-|–—]\\s*(?:score|marks|cgpa|gpa|[0-9]{1,2}(?:\\.[0-9]+)?%).*", "").trim();
                while (INSTITUTION_CLEAN_PREFIX.matcher(cleaned).find()) {
                    cleaned = INSTITUTION_CLEAN_PREFIX.matcher(cleaned).replaceFirst("").trim();
                }
                if (cleaned.length() >= 4
                        && !isGenericInstitutionWord(cleaned)
                        && !isExamBoard(cleaned)
                        && !INSTITUTION_PROSE_EXCLUSION.matcher(cleaned).find()) {
                    return cleaned;
                }
            }
        }

        return null;
    }

    private boolean isGenericInstitutionWord(String text) {
        String lower = text.toLowerCase().trim();
        return lower.equals("institute") || lower.equals("the institute")
                || lower.equals("college") || lower.equals("the college")
                || lower.equals("university") || lower.equals("the university")
                || lower.equals("school") || lower.equals("high school")
                || lower.equals("public school") || lower.equals("secondary school")
                || lower.equals("junior college") || lower.equals("vidyalaya")
                || lower.equals("convent") || lower.equals("polytechnic");
    }

    private String detectYearInChunk(String text) {
        Matcher rangeMatcher = YEAR_RANGE_PATTERN.matcher(text);
        if (rangeMatcher.find()) {
            return rangeMatcher.group(1).trim();
        }
        Matcher singleMatcher = SINGLE_YEAR_PATTERN.matcher(text);
        if (singleMatcher.find()) {
            return singleMatcher.group(1).trim();
        }
        return null;
    }

    private String detectScoreInChunk(String text) {
        Matcher cgpaMatcher = CGPA_PATTERN.matcher(text);
        if (cgpaMatcher.find()) {
            String val = cgpaMatcher.group(1) != null ? cgpaMatcher.group(1).trim() : cgpaMatcher.group(2).trim();
            return "CGPA: " + val;
        }
        Matcher pctMatcher = PERCENT_PATTERN.matcher(text);
        if (pctMatcher.find()) {
            return pctMatcher.group(1).trim();
        }
        Matcher scoreMatcher = SCORE_LABEL_PATTERN.matcher(text);
        if (scoreMatcher.find()) {
            return "Score: " + scoreMatcher.group(1).trim();
        }
        return null;
    }

    private static final Pattern UNSTRUCTURED_CERT_PATTERN = Pattern.compile(
            "(?i)\\b(?:certified\\s+in|certifications?\\s*[:\\-–—]|certificates?\\s*[:\\-–—]|credentials?\\s*[:\\-–—])\\s*([^\\n\\r]+?)(?=\\.\\s+[A-Z]|\\.\\s*$|$)"
    );

    public List<String> extractCertifications(String text) {
        if (text == null || text.isBlank()) {
            return Collections.emptyList();
        }

        Map<String, String> sections = segmentSections(text);
        if (sections.containsKey(SECTION_CERTIFICATIONS)) {
            String certText = sections.get(SECTION_CERTIFICATIONS);
            if (certText == null || certText.isBlank()) {
                return Collections.emptyList();
            }
            return extractCertificationsFromText(certText);
        } else if (!hasRecognizedSections(sections)) {
            // Unstructured snippet or inline text without formal sections
            Matcher m = UNSTRUCTURED_CERT_PATTERN.matcher(text);
            List<String> results = new ArrayList<>();
            while (m.find()) {
                String matchedPart = m.group(1);
                if (matchedPart != null && !matchedPart.isBlank()) {
                    List<String> extracted = extractCertificationsFromText(matchedPart);
                    for (String c : extracted) {
                        if (!results.contains(c)) {
                            results.add(c);
                        }
                    }
                }
            }
            return results;
        } else {
            // Structured resume with recognized sections, but NO certifications section
            return Collections.emptyList();
        }
    }

    private List<String> extractCertificationsFromText(String certText) {
        List<String> rawCandidates = new ArrayList<>();
        String[] lines = certText.split("\\r?\\n");
        StringBuilder currentEntry = new StringBuilder();

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) continue;

            // Stop if an OTHER heading or any recognized section heading is reached
            if (OTHER_HEADING_LINE.matcher(line).matches() || matchLineHeading(line) != null) {
                break;
            }

            // Check if this line starts with a bullet / numbering
            boolean startsWithBullet = line.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]]+.*");

            // Strip leading bullet or numbering
            String cleanLine = line.replaceFirst("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]\\s]+", "").trim();

            // Strip leading section label if present
            cleanLine = cleanLine.replaceFirst("^(?i)(?:certifications?|certificates?|credentials?|licenses?)\\s*:\\s*", "").trim();

            if (cleanLine.isEmpty()) continue;

            // Filter out achievement lines and description lines
            if (ACHIEVEMENT_CERT_FILTER.matcher(cleanLine).find() || CERT_DESCRIPTION_LINE_PREFIX.matcher(cleanLine).find()) {
                continue;
            }

            if (startsWithBullet) {
                if (currentEntry.length() > 0) {
                    rawCandidates.add(currentEntry.toString());
                    currentEntry.setLength(0);
                }
                currentEntry.append(cleanLine);
            } else {
                // Continuation line check
                if (currentEntry.length() > 0) {
                    String prev = currentEntry.toString().trim();
                    boolean endsWithPrepositionOrDash = prev.matches("(?i).*\\b(?:for|in|of|and|to|with|on|at|by|from|using)\\s*$")
                            || prev.matches(".*[-–—/]$");
                    boolean startsWithContinuation = cleanLine.matches("^(?:[”\"’]|–|—|-|covering|including|with|focusing|issued|by|at)\\b.*")
                            || Character.isLowerCase(cleanLine.charAt(0))
                            || (cleanLine.startsWith("(") && cleanLine.endsWith(")"));
                    boolean unclosedQuote = (countChar(prev, '“') > countChar(prev, '”'))
                            || (countChar(prev, '"') % 2 != 0);

                    if (endsWithPrepositionOrDash || startsWithContinuation || unclosedQuote || prev.length() < 45) {
                        currentEntry.append(" ").append(cleanLine);
                    } else {
                        rawCandidates.add(currentEntry.toString());
                        currentEntry.setLength(0);
                        currentEntry.append(cleanLine);
                    }
                } else {
                    currentEntry.append(cleanLine);
                }
            }
        }
        if (currentEntry.length() > 0) {
            rawCandidates.add(currentEntry.toString());
        }

        // Process each entry: strip trailing date metadata and split valid comma-separated certs
        List<String> processedCandidates = new ArrayList<>();
        for (String entry : rawCandidates) {
            String strippedDate = entry.replaceAll("(?i)(?:,\\s*|\\s+[-–—]\\s+|\\s+)(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+\\d{4}\\s*$", "").trim();
            strippedDate = strippedDate.replaceAll("(?i)\\s*\\((?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:tember)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)\\s+\\d{4}\\)\\s*$", "").trim();
            strippedDate = strippedDate.replaceAll("\\s*\\((?:19|20)\\d{2}\\)\\s*$", "").trim();

            List<String> subItems = splitCertLineByCommasSafely(strippedDate);
            processedCandidates.addAll(subItems);
        }

        List<String> results = new ArrayList<>();
        for (String candidate : processedCandidates) {
            String item = candidate.trim();
            // Clean leading prepositions/prefixes
            item = item.replaceFirst("^(?i)(?:certification\\s+(?:on|in|of)|certificate\\s+(?:on|in|of)|course\\s+(?:on|in|of)|certified\\s+in|proficient\\s+in|trained\\s+in|completed\\s+in|completed|and)\\s+", "").trim();

            // Remove replacement characters next to words (used as smart quotes in PDF extraction)
            item = item.replaceAll("(?<=\\w)\\uFFFD|\\uFFFD(?=\\w)", "");
            // Replace any standalone replacement characters between words with en-dash
            item = item.replaceAll("\\s*\\uFFFD+\\s*", " – ");
            // Strip any remaining quote characters
            item = item.replaceAll("[\"'\u201C\u201D\u2018\u2019]+", "").trim();

            // Clean trailing punctuation
            item = item.replaceAll("[,.;\\-–—]+$", "").trim();

            if (item.isEmpty() || item.length() < 3) continue;

            // Filter out standalone date metadata
            if (DATE_METADATA_PATTERN.matcher(item).matches()) {
                continue;
            }

            // Re-check achievement or description filter on cleaned item
            if (ACHIEVEMENT_CERT_FILTER.matcher(item).find() || CERT_DESCRIPTION_LINE_PREFIX.matcher(item).find() || OTHER_HEADING_LINE.matcher(item).matches()) {
                continue;
            }

            // Filter out paragraph sentences (long lines ending with period that look like prose descriptions)
            if (item.length() > 90 && (item.endsWith(".") || item.contains(". "))) {
                continue;
            }

            String normalized = normalizeCertification(item);
            if (!results.contains(normalized)) {
                results.add(normalized);
            }
        }

        return results;
    }

    private int countChar(String str, char c) {
        int count = 0;
        for (int i = 0; i < str.length(); i++) {
            if (str.charAt(i) == c) count++;
        }
        return count;
    }

    private List<String> splitCertLineByCommasSafely(String line) {
        // If line has comma followed by description clause (covering, including, demonstrating...), strip description!
        int commaIdx = line.indexOf(',');
        if (commaIdx > 0) {
            String afterComma = line.substring(commaIdx + 1).trim();
            String lower = afterComma.toLowerCase();
            if (lower.startsWith("covering") || lower.startsWith("including") || lower.startsWith("focusing")
                    || lower.startsWith("demonstrating") || lower.startsWith("demonstrated") || lower.startsWith("issued")
                    || lower.startsWith("grade") || lower.startsWith("with grade") || lower.startsWith("scored")) {
                line = line.substring(0, commaIdx).trim();
            }
        }

        List<String> rawTokens = splitByTopLevelDelimiters(line);
        if (rawTokens.size() <= 1) {
            return rawTokens;
        }

        List<String> validCerts = new ArrayList<>();
        for (String token : rawTokens) {
            String trimmed = token.trim();
            if (CERT_DESCRIPTION_LINE_PREFIX.matcher(trimmed).find() || ACHIEVEMENT_CERT_FILTER.matcher(trimmed).find() || DATE_METADATA_PATTERN.matcher(trimmed).matches()) {
                continue;
            }
            if (trimmed.length() >= 3) {
                validCerts.add(trimmed);
            }
        }

        if (validCerts.isEmpty()) {
            return List.of(line);
        }
        return validCerts;
    }

    private List<String> splitByTopLevelDelimiters(String line) {
        List<String> items = new ArrayList<>();
        int parenDepth = 0;
        int bracketDepth = 0;
        StringBuilder current = new StringBuilder();

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (c == '(') parenDepth++;
            else if (c == ')') parenDepth = Math.max(0, parenDepth - 1);
            else if (c == '[') bracketDepth++;
            else if (c == ']') bracketDepth = Math.max(0, bracketDepth - 1);

            if (parenDepth == 0 && bracketDepth == 0) {
                if (c == ',' || c == ';') {
                    String part = current.toString().trim();
                    if (!part.isEmpty()) {
                        items.add(part);
                    }
                    current.setLength(0);
                    continue;
                } else if (i + 5 <= line.length() && line.substring(i, i + 5).equalsIgnoreCase(" and ")) {
                    String part = current.toString().trim();
                    if (!part.isEmpty()) {
                        items.add(part);
                    }
                    current.setLength(0);
                    i += 4; // skip " and "
                    continue;
                }
            }
            current.append(c);
        }
        String lastPart = current.toString().trim();
        if (!lastPart.isEmpty()) {
            items.add(lastPart);
        }
        return items;
    }

    private String normalizeCertification(String item) {
        for (String canonical : CERTIFICATION_DATABASE) {
            if (canonical.equalsIgnoreCase(item)) {
                return canonical;
            }
        }
        return item;
    }

    private static final Pattern NUMBERED_PROJECT_PATTERN = Pattern.compile(
            "^\\s*(?:\\d+[\\.\\)]|\\[\\d+\\])\\s*(?:Project\\s*[\\d:]*\\s*)?(.+)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern BULLETED_PROJECT_PATTERN = Pattern.compile(
            "^\\s*(?:[-*•·▪●■□○∙–—▶►▸◆◇✓✔]|\\+\\s+|o\\s+)\\s*(?:Project\\s*[\\d:]*\\s*)?(.+)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern LABELED_PROJECT_PATTERN = Pattern.compile(
            "^\\s*(?:Project\\s*(?:\\d+|Name)?|Title)\\s*:\\s*(.+)$",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern ACTION_VERB_DESCRIPTION_PATTERN = Pattern.compile(
            "(?i)^(?:built|developed|designed|implemented|simulated|integrated|created|engineered|maintained|programmed|configured|collaborated|participated|worked|spearheaded|architected|enhanced|resolved|delivered|facilitated|supervised|assisted|managed|led|conducted|utilized|authored|completed|experienced)\\b"
    );

    private static final Pattern AUTOMATED_DESCRIPTION_PATTERN = Pattern.compile(
            "(?i)^automated\\s+(?:a|an|the|using|with|by|in|for|data|tasks?|process(?:es)?|pipeline|testing|deployment|workflow|scripts?)\\b"
    );

    private static final Set<String> NON_TITLE_PREFIXES = Set.of(
            "technologies", "technology", "tools", "tool", "tech stack", "environment",
            "duration", "role", "team", "team size", "link", "github", "live", "overview", "description",
            "responsibilities", "key features", "features", "frontend", "backend", "database", "databases",
            "languages", "language", "languages/database", "languages/databases", "frameworks", "libraries",
            "platform", "platforms", "client", "domain", "url", "website", "demo", "repo", "repository",
            "architecture", "methodologies"
    );

    public List<String> extractProjects(String text) {
        if (text == null || text.isBlank()) {
            return Collections.emptyList();
        }

        Map<String, String> sections = segmentSections(text);
        if (sections.containsKey(SECTION_PROJECTS)) {
            return extractProjectTitlesFromText(sections.get(SECTION_PROJECTS));
        }

        if (!hasRecognizedSections(sections)) {
            // Unstructured snippet
            List<String> titles = extractProjectTitlesFromText(text);
            if (!titles.isEmpty()) {
                return titles;
            }
            if (text.toLowerCase().contains("project")) {
                return extractLegacyProjectFallback(text);
            }
        }

        // Structured resume without PROJECTS section:
        // Only extract if an explicit inline project completion statement exists
        if (text.toLowerCase().contains("completed") && text.toLowerCase().contains("project")) {
            return extractLegacyProjectFallback(text);
        }

        return Collections.emptyList();
    }

    private List<String> extractLegacyProjectFallback(String text) {
        List<String> detectedProjects = new ArrayList<>();
        int projectCount = 0;
        for (String keyword : PROJECT_KEYWORDS) {
            Pattern pattern = Pattern.compile(Pattern.quote(keyword), Pattern.CASE_INSENSITIVE);
            Matcher matcher = pattern.matcher(text);
            while (matcher.find()) {
                projectCount++;
            }
        }

        int clamped = Math.min(projectCount, 3);
        if (clamped > 0) {
            detectedProjects.add(clamped + " Project" + (clamped != 1 ? "s" : "") + " Detected");
        }

        return detectedProjects;
    }

    public List<String> extractProjectTitlesFromText(String projectText) {
        List<String> titles = new ArrayList<>();
        if (projectText == null || projectText.isBlank()) {
            return titles;
        }

        String[] lines = projectText.split("\\r?\\n");
        boolean inProjectBlock = false;

        for (String rawLine : lines) {
            String line = rawLine.trim();
            if (line.isEmpty()) {
                inProjectBlock = false;
                continue;
            }

            // Stop if next section heading is reached
            if (matchLineHeading(line) != null) {
                break;
            }

            String candidate = null;
            Matcher numMatcher = NUMBERED_PROJECT_PATTERN.matcher(line);
            if (numMatcher.matches()) {
                candidate = numMatcher.group(1).trim();
            } else {
                Matcher bulletMatcher = BULLETED_PROJECT_PATTERN.matcher(line);
                if (bulletMatcher.matches()) {
                    candidate = bulletMatcher.group(1).trim();
                } else {
                    Matcher labeledMatcher = LABELED_PROJECT_PATTERN.matcher(line);
                    if (labeledMatcher.matches()) {
                        candidate = labeledMatcher.group(1).trim();
                    } else if (!inProjectBlock && isStandaloneProjectTitle(line)) {
                        candidate = line;
                    }
                }
            }

            if (candidate != null && !candidate.isEmpty()) {
                String cleanTitle = cleanProjectTitle(candidate);
                String formattedTitle = toTitleCaseIfAllCaps(cleanTitle);
                if (isValidProjectTitle(formattedTitle) && !containsIgnoreCase(titles, formattedTitle)) {
                    titles.add(formattedTitle);
                    inProjectBlock = true;
                    if (titles.size() >= 10) break;
                    continue;
                }
            }

            if (isMetadataOrDescriptionLine(line)) {
                inProjectBlock = true;
                continue;
            }
        }

        return titles;
    }

    private boolean isMetadataOrDescriptionLine(String line) {
        if (line == null || line.isBlank()) return false;
        String trimmed = line.trim();

        // 1. Label with colon
        int colonIdx = trimmed.indexOf(':');
        if (colonIdx > 0 && colonIdx <= 30) {
            String prefix = trimmed.substring(0, colonIdx).trim().toLowerCase();
            for (String nonTitle : NON_TITLE_PREFIXES) {
                if (prefix.equals(nonTitle) || prefix.startsWith(nonTitle)) {
                    return true;
                }
            }
        }

        // 2. Action verbs or automated descriptions
        if (ACTION_VERB_DESCRIPTION_PATTERN.matcher(trimmed).find()) {
            return true;
        }
        if (AUTOMATED_DESCRIPTION_PATTERN.matcher(trimmed).find()) {
            return true;
        }

        // 3. Bullets with long text
        if (trimmed.matches("^[-*•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD].*") && trimmed.length() > 25) {
            return true;
        }

        // 4. Long descriptive sentences ending with period or containing sentence breaks
        if (trimmed.length() > 60 && (trimmed.endsWith(".") || trimmed.contains(". "))) {
            return true;
        }

        return false;
    }

    private String toTitleCaseIfAllCaps(String text) {
        if (text == null || text.isEmpty()) return text;
        boolean hasLetters = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (Character.isLetter(c)) {
                hasLetters = true;
                if (Character.isLowerCase(c)) {
                    return text; // already mixed case
                }
            }
        }
        if (!hasLetters) return text;

        String[] words = text.toLowerCase().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < words.length; i++) {
            String w = words[i];
            if (!w.isEmpty()) {
                if (i > 0) sb.append(" ");
                if (w.equalsIgnoreCase("ats") || w.equalsIgnoreCase("ai") || w.equalsIgnoreCase("ml")
                        || w.equalsIgnoreCase("ui") || w.equalsIgnoreCase("ux") || w.equalsIgnoreCase("api")
                        || w.equalsIgnoreCase("cnc") || w.equalsIgnoreCase("sql") || w.equalsIgnoreCase("it")) {
                    sb.append(w.toUpperCase());
                } else {
                    sb.append(Character.toUpperCase(w.charAt(0))).append(w.substring(1));
                }
            }
        }
        return sb.toString();
    }

    private String cleanProjectTitle(String candidate) {
        String title = candidate.trim();
        // Remove surrounding markdown bold, bullets, quotes, or dashes
        title = title.replaceAll("^[*\"'`•·▪●■□○∙–—▶►▸◆◇✓✔?\\uFFFD\\d.)\\]\\s\\-]+", "").replaceAll("[*\"'`]+$", "").trim();

        // 1. Colon separator (e.g. "E-Commerce Platform: Built with Java")
        int colonIdx = title.indexOf(':');
        if (colonIdx > 0) {
            String beforeColon = title.substring(0, colonIdx).trim();
            if (!beforeColon.matches("(?i)^Project(?:\\s*\\d+)?$") && !beforeColon.equalsIgnoreCase("Title")) {
                title = beforeColon;
            } else {
                title = title.substring(colonIdx + 1).trim();
            }
        }

        // 2. Dash separators (" - ", " – ", " — ", " | ", or " \uFFFD ")
        int dashIdx = title.indexOf(" - ");
        if (dashIdx > 2) {
            title = title.substring(0, dashIdx).trim();
        }
        int emDashIdx = title.indexOf(" – ");
        if (emDashIdx > 2) {
            title = title.substring(0, emDashIdx).trim();
        }
        int longDashIdx = title.indexOf(" — ");
        if (longDashIdx > 2) {
            title = title.substring(0, longDashIdx).trim();
        }
        int pipeIdx = title.indexOf(" | ");
        if (pipeIdx > 2) {
            title = title.substring(0, pipeIdx).trim();
        }
        int ufffdIdx = title.indexOf(" \uFFFD ");
        if (ufffdIdx > 2) {
            title = title.substring(0, ufffdIdx).trim();
        }

        // 3. Trailing tech/dates in parentheses
        int parenIdx = title.indexOf('(');
        if (parenIdx > 3) {
            title = title.substring(0, parenIdx).trim();
        }

        // 4. Trailing tech in brackets
        int bracketIdx = title.indexOf('[');
        if (bracketIdx > 3) {
            title = title.substring(0, bracketIdx).trim();
        }

        // 5. First sentence break if followed by space (e.g. "Resume Fit Analyzer. Developed with Spring Boot.")
        int dotIdx = title.indexOf(". ");
        if (dotIdx > 3 && dotIdx <= 50) {
            String beforeDot = title.substring(0, dotIdx).trim();
            if (isValidProjectTitle(beforeDot)) {
                title = beforeDot;
            }
        }

        // Remove trailing punctuation
        title = title.replaceAll("[:\\-–—,;.\\uFFFD]+$", "").trim();
        return title;
    }

    private boolean isValidProjectTitle(String title) {
        if (title == null || title.length() < 3 || title.length() > 80) {
            return false;
        }
        // Sentence breaks disqualify a title candidate
        if (title.contains(". ") || title.contains("; ")) {
            return false;
        }
        String lower = title.toLowerCase().trim();
        if (isGenericProjectKeyword(lower)) {
            return false;
        }
        if (ACTION_VERB_DESCRIPTION_PATTERN.matcher(title).find()) {
            return false;
        }
        if (AUTOMATED_DESCRIPTION_PATTERN.matcher(title).find()) {
            return false;
        }
        for (String nonTitle : NON_TITLE_PREFIXES) {
            if (lower.startsWith(nonTitle)) {
                return false;
            }
        }
        if (lower.contains("http://") || lower.contains("https://") || lower.contains("github.com") || lower.contains("@")) {
            return false;
        }
        return true;
    }

    private boolean isGenericProjectKeyword(String text) {
        String lower = text.toLowerCase().trim();
        for (String kw : PROJECT_KEYWORDS) {
            if (lower.equals(kw) || lower.equals(kw + "s") || lower.equals(kw + " 1") || lower.equals(kw + " 2")) {
                return true;
            }
        }
        return false;
    }

    private boolean isStandaloneProjectTitle(String line) {
        if (line == null || line.length() < 3 || line.length() > 80) return false;
        boolean hasSeparator = line.contains(":") || line.contains(" - ") || line.contains(" – ")
                || line.contains(" — ") || line.contains(" | ") || line.contains(" \uFFFD ");
        if (!hasSeparator && (line.endsWith(".") || line.endsWith("!") || line.endsWith("?"))) {
            return false;
        }
        String titlePart = cleanProjectTitle(line);
        return isValidProjectTitle(titlePart);
    }

    private boolean containsIgnoreCase(List<String> list, String item) {
        for (String s : list) {
            if (s.equalsIgnoreCase(item)) return true;
        }
        return false;
    }
}
