package com.resumeanalyzer.catalog;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public final class SkillCatalog {

    public static final String CATALOG_VERSION = "1.1.0";

    private SkillCatalog() {
    }

    public static final List<String> CANONICAL_SKILLS = List.of(
            "Java",
            "Python",
            "C",
            "C++",
            "HTML",
            "CSS",
            "JavaScript",
            "React",
            "Node.js",
            "FastAPI",
            "Spring Boot",
            "Hibernate",
            "REST API",
            "Microservices",
            "MySQL",
            "MongoDB",
            "SQL",
            "Git",
            "Docker",
            "Kubernetes",
            "CI/CD",
            "AWS",
            "Azure",
            "Cloud Computing",
            "Cloud Architecture",
            "Linux",
            "Networking",
            "Excel",
            "Power BI",
            "Data Visualization",
            "Statistics",
            "Pandas",
            "Machine Learning",
            "Deep Learning",
            "TensorFlow",
            "PyTorch",
            "NLP",
            "ETL",
            "Data Warehousing",
            "Data Processing",
            "OOP",
            "Problem Solving",
            "Algorithms",
            "Data Structures",
            "DSA",
            "Manual Testing",
            "Selenium",
            "JUnit",
            "Bug Tracking",
            "Swift",
            "SwiftUI",
            "UIKit",
            "Objective-C",
            "Xcode",
            "iOS Development",
            "Embedded C",
            "Microcontrollers",
            "RTOS",
            "Debugging",
            "Responsive Design",
            "Communication",
            "Requirement Analysis",
            "Documentation",
            "Cyber Security",
            "SIEM",
            "Risk Assessment",
            "Spark",
            "Bootstrap",
            "System Design",
            "PostgreSQL",
            "TypeScript",
            "Next.js",
            "Vue.js",
            "Express.js",
            "GCP",
            "Scikit-learn"
    );

    public static final List<SkillAliasRule> ALIAS_RULES;

    public static final Map<String, List<SkillAliasRule>> ALIAS_RULES_BY_SKILL;

    /**
     * Legacy string-based alias map preserved with 100% key-order, alias-list,
     * and unmodifiable collection parity with the pre-3.4a catalog.
     */
    public static final Map<String, List<String>> SKILL_ALIASES;

    static {
        List<SkillAliasRule> rules = new ArrayList<>();

        // Programming Languages
        add(rules, "Java", "Java", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Core Java", "Java", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Java SE", "Java", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Python", "Python", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Python3", "Python", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Python Programming", "Python", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "C", "C", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, true, "GUARD_C_LANG", "Guarded against C++, C#, Grade C, Type-C, USB-C, etc.");
        add(rules, "C Language", "C", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "C++", "C++", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "CPP", "C++", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "C Plus Plus", "C++", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "JavaScript", "JavaScript", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "JS", "JavaScript", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "ECMAScript", "JavaScript", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        // Frontend
        add(rules, "HTML", "HTML", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "HTML5", "HTML", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "CSS", "CSS", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "CSS3", "CSS", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "React", "React", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "ReactJS", "React", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "React.js", "React", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        // Backend
        add(rules, "Node.js", "Node.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "NodeJS", "Node.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "FastAPI", "FastAPI", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Fast API", "FastAPI", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Spring Boot", "Spring Boot", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Spring", "Spring Boot", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, true, "GUARD_SPRING_NOT_SEASON", "Legacy broad alias retained for compatibility; review in Phase 3.4d");
        add(rules, "SpringBoot", "Spring Boot", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Hibernate", "Hibernate", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Hibernate ORM", "Hibernate", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "REST API", "REST API", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "REST APIs", "REST API", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "RESTful API", "REST API", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "RESTful APIs", "REST API", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        // Database
        add(rules, "MySQL", "MySQL", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "My SQL", "MySQL", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "MongoDB", "MongoDB", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Mongo DB", "MongoDB", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "SQL", "SQL", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Structured Query Language", "SQL", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        // Version Control
        add(rules, "Git", "Git", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "GitHub", "Git", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Hosted platform alias retained for compatibility; review in Phase 3.4d");
        add(rules, "Github", "Git", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Legacy casing variant retained for exact parity; review in Phase 3.4d");

        add(rules, "Docker", "Docker", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Docker Container", "Docker", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Kubernetes", "Kubernetes", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "K8s", "Kubernetes", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "CI/CD", "CI/CD", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "CI CD", "CI/CD", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Continuous Integration", "CI/CD", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "CI alone without CD; retained for compatibility");

        // Cloud
        add(rules, "AWS", "AWS", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Amazon Web Services", "AWS", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "EC2", "AWS", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "AWS-specific compute service");
        add(rules, "S3", "AWS", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "AWS-specific object storage service");
        add(rules, "Lambda", "AWS", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "AWS-specific serverless service");

        add(rules, "Azure", "Azure", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Microsoft Azure", "Azure", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Cloud Computing", "Cloud Computing", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Cloud Technologies", "Cloud Computing", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, null, null);
        add(rules, "Cloud Platforms", "Cloud Computing", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, null, null);
        add(rules, "Cloud Infrastructure", "Cloud Computing", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, null, null);

        add(rules, "Cloud Architecture", "Cloud Architecture", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Cloud Architect", "Cloud Architecture", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, null, null);

        // Data Science
        add(rules, "Pandas", "Pandas", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Pandas Library", "Pandas", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, null, null);

        add(rules, "Statistics", "Statistics", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Statistical Analysis", "Statistics", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Power BI", "Power BI", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "PowerBI", "Power BI", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Data Visualization", "Data Visualization", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Visualization", "Data Visualization", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Legacy broad alias retained for compatibility; review in Phase 3.4d");

        // AI
        add(rules, "Machine Learning", "Machine Learning", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "ML", "Machine Learning", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, true, "GUARD_ML_ACRONYM", "Short acronym guarded by ML_PATTERN");

        add(rules, "Deep Learning", "Deep Learning", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "DL", "Deep Learning", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, true, "GUARD_DL_NOT_LICENSE", "Short acronym guarded against driver's license");

        add(rules, "TensorFlow", "TensorFlow", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Tensor Flow", "TensorFlow", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "PyTorch", "PyTorch", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "TorchVision", "PyTorch", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "PyTorch vision library");
        add(rules, "TorchText", "PyTorch", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "PyTorch text library");

        add(rules, "NLP", "NLP", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Natural Language Processing", "NLP", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        // Data Engineering
        add(rules, "ETL", "ETL", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Extract Transform Load", "ETL", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Data Warehouse", "Data Warehousing", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Data Warehousing", "Data Warehousing", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Data Processing", "Data Processing", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Data Pipeline", "Data Processing", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Broad pipeline term retained for compatibility");

        // CS Fundamentals
        add(rules, "OOP", "OOP", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Object Oriented Programming", "OOP", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Algorithms", "Algorithms", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Algorithm Design", "Algorithms", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Data Structures", "Data Structures", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "DS & Algo", "Data Structures", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, "GUARD_DS_NOT_BRANCH", "Guarded against CSE(DS) degree branch labels");
        add(rules, "DS/Algo", "Data Structures", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, "GUARD_DS_NOT_BRANCH", "Guarded against CSE(DS) degree branch labels");

        add(rules, "DSA", "DSA", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Data Structures and Algorithms", "DSA", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Problem Solving", "Problem Solving", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Analytical Thinking", "Problem Solving", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, null, null);

        // Testing
        add(rules, "Manual Testing", "Manual Testing", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Software Testing", "Manual Testing", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Legacy broad alias retained for compatibility; review in Phase 3.4d");

        add(rules, "Selenium", "Selenium", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Selenium WebDriver", "Selenium", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "JUnit", "JUnit", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "JUnit5", "JUnit", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Bug Tracking", "Bug Tracking", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Bug Fixing", "Bug Tracking", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Legacy broad alias retained for compatibility");

        // iOS
        add(rules, "Swift", "Swift", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, true, "GUARD_SWIFT_NOT_BANKING", "Guarded against SWIFT banking code/transfer");
        add(rules, "Swift Language", "Swift", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Swift Programming", "Swift", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "SwiftUI", "SwiftUI", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "UIKit", "UIKit", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Objective-C", "Objective-C", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Objective C", "Objective-C", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Xcode", "Xcode", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "iOS Development", "iOS Development", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "iOS", "iOS Development", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Legacy broad OS alias retained for compatibility; review in Phase 3.4d");

        // Embedded
        add(rules, "Embedded C", "Embedded C", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Embedded-C", "Embedded C", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Microcontroller", "Microcontrollers", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Microcontrollers", "Microcontrollers", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Arduino", "Microcontrollers", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "Microcontroller board platform");
        add(rules, "ESP32", "Microcontrollers", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "Microcontroller chip family");
        add(rules, "ESP8266", "Microcontrollers", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "Microcontroller chip family");
        add(rules, "STM32", "Microcontrollers", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "Microcontroller chip family");
        add(rules, "8051", "Microcontrollers", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "Microcontroller chip family");
        add(rules, "PIC", "Microcontrollers", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "Microcontroller chip family");

        add(rules, "RTOS", "RTOS", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "FreeRTOS", "RTOS", AliasMatchType.IMPLIED_BY_COMPONENT, AliasScope.RESUME_ONLY, false, null, "Concrete RTOS implementation");
        add(rules, "Real Time Operating System", "RTOS", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Debugging", "Debugging", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Debug", "Debugging", AliasMatchType.EXACT, AliasScope.RESUME_ONLY, false, null, null);

        // Misc
        add(rules, "Responsive Design", "Responsive Design", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Responsive UI", "Responsive Design", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Communication", "Communication", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, "GUARD_COMM_NOT_ECE", "Guarded against Electronics & Communication Engineering");
        add(rules, "Communication Skills", "Communication", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, "GUARD_COMM_NOT_ECE", "Guarded against Electronics & Communication Engineering");

        add(rules, "Requirement Analysis", "Requirement Analysis", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Requirements Gathering", "Requirement Analysis", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Documentation", "Documentation", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Technical Documentation", "Documentation", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Cyber Security", "Cyber Security", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Cybersecurity", "Cyber Security", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "SIEM", "SIEM", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Security Information and Event Management", "SIEM", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Risk Assessment", "Risk Assessment", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Risk Analysis", "Risk Assessment", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Spark", "Spark", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Apache Spark", "Spark", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Bootstrap", "Bootstrap", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Bootstrap Framework", "Bootstrap", AliasMatchType.EXACT_SYNONYM, AliasScope.RESUME_ONLY, false, null, null);

        add(rules, "System Design", "System Design", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Software Architecture", "System Design", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, false, null, "Legacy broad alias retained for compatibility");

        // Phase 3.6 Catalog Expansion
        add(rules, "PostgreSQL", "PostgreSQL", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Postgres", "PostgreSQL", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Postgre SQL", "PostgreSQL", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "PostgreSQL database", "PostgreSQL", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "TypeScript", "TypeScript", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Type Script", "TypeScript", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Next.js", "Next.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "NextJS", "Next.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Next JS", "Next.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Vue.js", "Vue.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "VueJS", "Vue.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Vue JS", "Vue.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Vue", "Vue.js", AliasMatchType.AMBIGUOUS_CONSERVATIVE, AliasScope.RESUME_ONLY, true, "GUARD_VUE_NOT_PROSE", "Case-sensitive and guarded against non-tech Vue uses");

        add(rules, "Express.js", "Express.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "ExpressJS", "Express.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Express JS", "Express.js", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "GCP", "GCP", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Google Cloud Platform", "GCP", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "Google Cloud", "GCP", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        add(rules, "Scikit-learn", "Scikit-learn", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "scikit learn", "Scikit-learn", AliasMatchType.EXACT, AliasScope.BOTH_JD_AND_RESUME, false, null, null);
        add(rules, "sklearn", "Scikit-learn", AliasMatchType.EXACT_SYNONYM, AliasScope.BOTH_JD_AND_RESUME, false, null, null);

        ALIAS_RULES = List.copyOf(rules);

        Map<String, List<SkillAliasRule>> grouped = new LinkedHashMap<>();
        for (SkillAliasRule rule : ALIAS_RULES) {
            grouped.computeIfAbsent(rule.canonicalSkill(), k -> new ArrayList<>()).add(rule);
        }

        Map<String, List<SkillAliasRule>> immutableRulesBySkill = new LinkedHashMap<>();
        Map<String, List<String>> legacyAliases = new LinkedHashMap<>();
        for (Map.Entry<String, List<SkillAliasRule>> entry : grouped.entrySet()) {
            List<SkillAliasRule> ruleList = List.copyOf(entry.getValue());
            immutableRulesBySkill.put(entry.getKey(), ruleList);
            legacyAliases.put(
                    entry.getKey(),
                    ruleList.stream().map(SkillAliasRule::alias).toList()
            );
        }

        ALIAS_RULES_BY_SKILL = Collections.unmodifiableMap(immutableRulesBySkill);
        SKILL_ALIASES = Collections.unmodifiableMap(legacyAliases);
    }

    private static void add(
            List<SkillAliasRule> rules,
            String alias,
            String canonicalSkill,
            AliasMatchType matchType,
            AliasScope scope,
            boolean caseSensitive,
            String guardRuleId,
            String notes
    ) {
        rules.add(new SkillAliasRule(alias, canonicalSkill, matchType, scope, caseSensitive, guardRuleId, notes));
    }

    public static List<String> getAliasesForSkill(String skill) {
        return SKILL_ALIASES.getOrDefault(skill, List.of(skill));
    }

    public static List<SkillAliasRule> getAliasRulesForSkill(String skill) {
        return ALIAS_RULES_BY_SKILL.getOrDefault(skill, List.of());
    }

    public static List<SkillAliasRule> getAliasRulesByType(AliasMatchType matchType) {
        if (matchType == null) {
            return List.of();
        }
        return ALIAS_RULES.stream()
                .filter(rule -> rule.matchType() == matchType)
                .toList();
    }
}
