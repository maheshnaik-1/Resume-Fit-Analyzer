package com.resumeanalyzer.service;

import com.resumeanalyzer.catalog.SkillCatalog;
import com.resumeanalyzer.exception.InvalidFileException;
import com.resumeanalyzer.exception.PdfParsingException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class PdfExtractorService {

    public static final int MAX_FILE_SIZE = 5 * 1024 * 1024; // 5 MB limit (5,242,880 bytes)
    public static final int MAX_PAGES = 50;
    public static final int MAX_FILENAME_LENGTH = 255;

    private static final int MARGIN_BAND_LINES = 2;
    private static final int MIN_REPEATING_HEADER_FOOTER_LEN = 10;

    private static final Pattern SOFT_HYPHEN_WRAP_PATTERN = Pattern.compile("\u00AD[ \\t]*\\r?\\n[ \\t]*");
    private static final Pattern HYPHENATED_WRAP_PATTERN = Pattern.compile("([A-Za-z]{2,})-[ \\t]*\\r?\\n[ \\t]*([A-Za-z]{2,})");
    private static final Pattern SPLIT_SKILL_WRAP_PATTERN = Pattern.compile("([A-Za-z]{2,})[ \\t]*\\r?\\n[ \\t]*([A-Za-z]{2,})");
    private static final Pattern UPPERCASE_LIGATURE_PATTERN = Pattern.compile("([A-Z]+)(ffi|ffl|ff|fi|fl)([A-Z]{2,})");
    private static final String DATE_MONTH_TOKEN = "(?:Jan(?:uary)?|Feb(?:ruary)?|Mar(?:ch)?|Apr(?:il)?|May|Jun(?:e)?|Jul(?:y)?|Aug(?:ust)?|Sep(?:t(?:ember)?)?|Oct(?:ober)?|Nov(?:ember)?|Dec(?:ember)?)";
    private static final String DATE_START_TOKEN = "(?:" + DATE_MONTH_TOKEN + "[ \\t]+(?:19\\d{2}|20\\d{2})|(?:0?[1-9]|1[0-2])/(?:19\\d{2}|20\\d{2})|(?:19\\d{2}|20\\d{2}))";
    private static final String DATE_END_TOKEN = "(?:" + DATE_MONTH_TOKEN + "[ \\t]+(?:19\\d{2}|20\\d{2})|(?:0?[1-9]|1[0-2])/(?:19\\d{2}|20\\d{2})|(?:19\\d{2}|20\\d{2})|Present|Current|Till[ \\t]+Date|Now)";
    private static final Pattern SPLIT_DATE_RANGE_PATTERN = Pattern.compile(
            "(?i)(?<![\\d./-])(" + DATE_START_TOKEN + ")(?:[ \\t]*([-–—])[ \\t]*\\r?\\n[ \\t]*|[ \\t]*\\r?\\n[ \\t]*([-–—])[ \\t]*)(" + DATE_END_TOKEN + ")(?![\\d./])"
    );
    private static final Pattern PAGE_NUMBER_NORMALIZE_PATTERN = Pattern.compile("(?i)\\bpage\\s+\\d+(?:\\s+of\\s+\\d+)?\\b|\\b\\d+\\s*/\\s*\\d+\\b");
    private static final Pattern SECTION_HEADING_GUARD_PATTERN = Pattern.compile(
            "(?i)^(?:summary|objective|profile|skills?|technical\\s+skills?|experience|work\\s+experience|projects?|education|certifications?|achievements?|awards?|languages?|references?)\\s*:?$"
    );

    private static final Map<String, String> SINGLE_TOKEN_CANONICAL_SKILLS = buildSingleTokenCanonicalSkills();

    private static Map<String, String> buildSingleTokenCanonicalSkills() {
        Map<String, String> map = new HashMap<>();
        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            boolean eligibleLength = skill.length() >= 6 || "MySQL".equals(skill);
            if (eligibleLength && skill.indexOf(' ') < 0 && skill.indexOf('/') < 0 && skill.indexOf('.') < 0) {
                map.put(skill.toLowerCase(Locale.ROOT), skill);
            }
        }
        return map;
    }

    private static final Set<String> ALL_CANONICAL_LOWER = buildAllCanonicalLower();

    private static Set<String> buildAllCanonicalLower() {
        Set<String> set = new HashSet<>();
        for (String skill : SkillCatalog.CANONICAL_SKILLS) {
            set.add(skill.toLowerCase(Locale.ROOT));
        }
        return set;
    }

    /**
     * Strips directory traversal segments, drive prefixes, and control characters from an
     * uploaded filename so unsafe paths are never stored in history or echoed to clients.
     */
    public static String sanitizeFilename(String rawFilename) {
        if (rawFilename == null) {
            return "";
        }
        // Strip CR/LF/NUL and other ASCII control characters
        String cleaned = rawFilename.replaceAll("[\\p{Cntrl}]", "").trim();
        if (cleaned.isEmpty()) {
            return "";
        }
        // Keep only the basename after the last '/' or '\\'
        int lastSlash = Math.max(cleaned.lastIndexOf('/'), cleaned.lastIndexOf('\\'));
        if (lastSlash >= 0) {
            cleaned = cleaned.substring(lastSlash + 1).trim();
        }
        if (cleaned.equals(".") || cleaned.equals("..")) {
            return "";
        }
        if (cleaned.length() > MAX_FILENAME_LENGTH) {
            String lower = cleaned.toLowerCase();
            if (lower.endsWith(".pdf")) {
                cleaned = cleaned.substring(0, MAX_FILENAME_LENGTH - 4) + cleaned.substring(cleaned.length() - 4);
            } else {
                cleaned = cleaned.substring(0, MAX_FILENAME_LENGTH);
            }
        }
        return cleaned;
    }

    public String extractText(MultipartFile file) {
        if (file == null) {
            throw new InvalidFileException("The uploaded file is empty. Please upload a valid resume PDF.");
        }

        String safeFilename = sanitizeFilename(file.getOriginalFilename());

        // 1. Validate extension before reading bytes into JVM heap
        validateExtension(safeFilename);

        // 2. Reject empty or oversized uploads before loading payload into memory
        if (file.isEmpty() || file.getSize() == 0) {
            throw new InvalidFileException("The uploaded file is empty. Please upload a valid resume PDF.");
        }
        if (file.getSize() > MAX_FILE_SIZE) {
            throw new InvalidFileException("File size exceeds the 5 MB limit. Please upload a smaller PDF.");
        }

        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (IOException e) {
            throw new PdfParsingException("Unable to parse the PDF file. The file may be corrupted, encrypted, or password-protected.", e);
        }

        return extractText(safeFilename, bytes);
    }

    public String extractText(String filename, byte[] bytes) {
        String safeFilename = sanitizeFilename(filename);

        // 1. Validate File Extension (.pdf case-insensitive)
        validateExtension(safeFilename);

        // 2. Validate Empty File
        if (bytes == null || bytes.length == 0) {
            throw new InvalidFileException("The uploaded file is empty. Please upload a valid resume PDF.");
        }

        // 3. Validate 5 MB Size Limit
        if (bytes.length > MAX_FILE_SIZE) {
            throw new InvalidFileException("File size exceeds the 5 MB limit. Please upload a smaller PDF.");
        }

        // 4. Validate PDF Header Magic Bytes (%PDF)
        if (bytes.length < 4 || bytes[0] != '%' || bytes[1] != 'P' || bytes[2] != 'D' || bytes[3] != 'F') {
            throw new InvalidFileException("Invalid PDF file. The uploaded file is not a valid PDF document.");
        }

        // 5. Extract Text strictly in memory with PDFBox 3.x Loader API (no temp files written)
        String text;
        try (PDDocument document = Loader.loadPDF(bytes)) {
            if (document.isEncrypted()) {
                throw new PdfParsingException("Unable to parse the PDF file. The file may be corrupted, encrypted, or password-protected.");
            }
            int pageCount = document.getNumberOfPages();
            if (pageCount <= 0) {
                throw new PdfParsingException("Unable to parse the PDF file. The file may be corrupted, encrypted, or password-protected.");
            }
            if (pageCount > MAX_PAGES) {
                throw new InvalidFileException("PDF exceeds the maximum allowed limit of " + MAX_PAGES + " pages. Please upload a shorter resume.");
            }
            PDFTextStripper stripper = new PDFTextStripper();
            if (pageCount == 1) {
                text = stripper.getText(document);
            } else {
                List<String> pageTexts = new ArrayList<>(pageCount);
                for (int p = 1; p <= pageCount; p++) {
                    stripper.setStartPage(p);
                    stripper.setEndPage(p);
                    pageTexts.add(stripper.getText(document));
                }
                text = stripRepeatingHeadersAndFooters(pageTexts);
            }
        } catch (InvalidFileException | PdfParsingException e) {
            throw e;
        } catch (Exception e) {
            throw new PdfParsingException("Unable to parse the PDF file. The file may be corrupted, encrypted, or password-protected.", e);
        }

        // 6. Normalize soft hyphens & line-wrapped canonical technology names safely
        String normalizedText = normalizeWrappedText(text);

        // 7. Validate Extractable Text Content (>= 10 chars)
        String cleanedText = normalizedText.trim();
        if (cleanedText.length() < 10) {
            throw new InvalidFileException("No readable text found in the PDF. Scanned or image-only documents without an embedded text layer are not supported.");
        }

        return cleanedText;
    }

    /**
     * Suppresses only reliably repeating top/bottom margin lines across multi-page PDFs.
     * Never removes middle body lines, bullet lines, or known resume section headings.
     */
    static String stripRepeatingHeadersAndFooters(List<String> pageTexts) {
        if (pageTexts == null || pageTexts.size() < 2) {
            return pageTexts == null || pageTexts.isEmpty() ? "" : (pageTexts.get(0) != null ? pageTexts.get(0) : "");
        }
        int pageCount = pageTexts.size();
        int threshold = pageCount == 2 ? 2 : (int) Math.ceil(pageCount * 0.6);

        List<List<String>> pagesLines = new ArrayList<>(pageCount);
        Map<String, Integer> topCounts = new HashMap<>();
        Map<String, Integer> bottomCounts = new HashMap<>();

        for (String pageText : pageTexts) {
            List<String> lines = new ArrayList<>();
            if (pageText != null) {
                for (String raw : pageText.split("\\r?\\n")) {
                    String trimmed = raw.trim();
                    if (!trimmed.isEmpty()) {
                        lines.add(trimmed);
                    }
                }
            }
            pagesLines.add(lines);
            if (lines.size() <= 3) {
                continue;
            }

            Set<String> seenTop = new HashSet<>();
            int topEnd = Math.min(MARGIN_BAND_LINES, lines.size());
            for (int i = 0; i < topEnd; i++) {
                String candidate = lines.get(i);
                if (isEligibleHeaderFooterCandidate(candidate)) {
                    seenTop.add(normalizeMarginLine(candidate));
                }
            }
            seenTop.forEach(k -> topCounts.merge(k, 1, Integer::sum));

            Set<String> seenBottom = new HashSet<>();
            int bottomStart = Math.max(topEnd, lines.size() - MARGIN_BAND_LINES);
            for (int i = bottomStart; i < lines.size(); i++) {
                String candidate = lines.get(i);
                if (isEligibleHeaderFooterCandidate(candidate)) {
                    seenBottom.add(normalizeMarginLine(candidate));
                }
            }
            seenBottom.forEach(k -> bottomCounts.merge(k, 1, Integer::sum));
        }

        StringBuilder sb = new StringBuilder();
        for (List<String> lines : pagesLines) {
            int topEnd = Math.min(MARGIN_BAND_LINES, lines.size());
            int bottomStart = Math.max(topEnd, lines.size() - MARGIN_BAND_LINES);
            boolean canStrip = lines.size() > 3;

            for (int i = 0; i < lines.size(); i++) {
                String line = lines.get(i);
                boolean drop = false;
                if (canStrip && isEligibleHeaderFooterCandidate(line)) {
                    String key = normalizeMarginLine(line);
                    if (i < topEnd && topCounts.getOrDefault(key, 0) >= threshold) {
                        drop = true;
                    } else if (i >= bottomStart && bottomCounts.getOrDefault(key, 0) >= threshold) {
                        drop = true;
                    }
                }
                if (!drop) {
                    sb.append(line).append('\n');
                }
            }
        }
        return sb.toString();
    }

    private static boolean isEligibleHeaderFooterCandidate(String line) {
        if (line == null || line.length() < MIN_REPEATING_HEADER_FOOTER_LEN) {
            return false;
        }
        if (line.startsWith("-") || line.startsWith("•") || line.startsWith("*") || line.startsWith("·")) {
            return false;
        }
        return !SECTION_HEADING_GUARD_PATTERN.matcher(line).matches();
    }

    private static String normalizeMarginLine(String line) {
        String normalized = PAGE_NUMBER_NORMALIZE_PATTERN.matcher(line).replaceAll("page #");
        return normalized.replaceAll("\\s+", " ").trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Rejoins Unicode soft hyphens and line-wrapped canonical technology names while preserving
     * normal word boundaries, standalone skills, and unrelated multi-line text.
     */
    static String normalizeWrappedText(String text) {
        if (text == null || text.isEmpty()) {
            return "";
        }
        // 1. Normalize non-breaking spaces, raw Unicode ligatures, and soft hyphens
        String out = text.replace('\u00A0', ' ')
                .replace("\uFB00", "ff")
                .replace("\uFB01", "fi")
                .replace("\uFB02", "fl")
                .replace("\uFB03", "ffi")
                .replace("\uFB04", "ffl")
                .replace("\uFB05", "st")
                .replace("\uFB06", "st");
        out = SOFT_HYPHEN_WRAP_PATTERN.matcher(out).replaceAll("");
        out = out.replace("\u00AD", "");

        // Repair lowercase expanded ligatures embedded inside ALL-CAPS words (e.g., "CERTIfiCATIONS" -> "CERTIFICATIONS")
        Matcher ligMatcher = UPPERCASE_LIGATURE_PATTERN.matcher(out);
        if (ligMatcher.find()) {
            StringBuilder ligSb = new StringBuilder(out.length());
            do {
                ligMatcher.appendReplacement(ligSb, Matcher.quoteReplacement(
                        ligMatcher.group(1) + ligMatcher.group(2).toUpperCase(Locale.ROOT) + ligMatcher.group(3)
                ));
            } while (ligMatcher.find());
            ligMatcher.appendTail(ligSb);
            out = ligSb.toString();
        }

        // 2. Rejoin explicit hyphenated line wraps ONLY when the joined token is a known single-token canonical skill
        Matcher hyphenMatcher = HYPHENATED_WRAP_PATTERN.matcher(out);
        StringBuilder hyphenSb = new StringBuilder(out.length());
        while (hyphenMatcher.find()) {
            String left = hyphenMatcher.group(1);
            String right = hyphenMatcher.group(2);
            String joinedLower = (left + right).toLowerCase(Locale.ROOT);
            String canonical = SINGLE_TOKEN_CANONICAL_SKILLS.get(joinedLower);
            if (canonical != null) {
                hyphenMatcher.appendReplacement(hyphenSb, Matcher.quoteReplacement(left + right));
            } else {
                hyphenMatcher.appendReplacement(hyphenSb, Matcher.quoteReplacement(hyphenMatcher.group(0)));
            }
        }
        hyphenMatcher.appendTail(hyphenSb);
        out = hyphenSb.toString();

        // 3. Rejoin unhyphenated line wraps ONLY when the joined token is a known single-token canonical skill
        //    AND the left fragment is not itself a standalone canonical skill (so e.g. "Java\nScript" stays separate).
        Matcher splitMatcher = SPLIT_SKILL_WRAP_PATTERN.matcher(out);
        StringBuilder splitSb = new StringBuilder(out.length());
        while (splitMatcher.find()) {
            String left = splitMatcher.group(1);
            String right = splitMatcher.group(2);
            String leftLower = left.toLowerCase(Locale.ROOT);
            String joinedLower = (left + right).toLowerCase(Locale.ROOT);
            if (!ALL_CANONICAL_LOWER.contains(leftLower) && SINGLE_TOKEN_CANONICAL_SKILLS.containsKey(joinedLower)) {
                splitMatcher.appendReplacement(splitSb, Matcher.quoteReplacement(left + right));
            } else {
                splitMatcher.appendReplacement(splitSb, Matcher.quoteReplacement(splitMatcher.group(0)));
            }
        }
        splitMatcher.appendTail(splitSb);
        out = splitSb.toString();

        // 4. Rejoin employment date ranges split across a single line break at a dash separator
        Matcher dateWrapMatcher = SPLIT_DATE_RANGE_PATTERN.matcher(out);
        if (dateWrapMatcher.find()) {
            StringBuilder dateSb = new StringBuilder(out.length());
            do {
                String startDate = dateWrapMatcher.group(1);
                String dash = dateWrapMatcher.group(2) != null ? dateWrapMatcher.group(2) : dateWrapMatcher.group(3);
                String endDate = dateWrapMatcher.group(4);
                dateWrapMatcher.appendReplacement(dateSb, Matcher.quoteReplacement(startDate + " " + dash + " " + endDate));
            } while (dateWrapMatcher.find());
            dateWrapMatcher.appendTail(dateSb);
            out = dateSb.toString();
        }
        return out;
    }

    private void validateExtension(String filename) {
        if (filename == null || filename.isEmpty() || !filename.toLowerCase().endsWith(".pdf")) {
            throw new InvalidFileException("Invalid file format. Only PDF documents (.pdf) are supported.");
        }
    }
}
