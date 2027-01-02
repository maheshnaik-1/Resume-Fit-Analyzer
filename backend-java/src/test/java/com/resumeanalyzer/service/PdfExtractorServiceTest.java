package com.resumeanalyzer.service;

import com.resumeanalyzer.exception.InvalidFileException;
import com.resumeanalyzer.exception.PdfParsingException;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.encryption.AccessPermission;
import org.apache.pdfbox.pdmodel.encryption.StandardProtectionPolicy;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;

import static org.junit.jupiter.api.Assertions.*;

public class PdfExtractorServiceTest {

    private PdfExtractorService extractorService;

    @BeforeEach
    void setUp() {
        extractorService = new PdfExtractorService();
    }

    private byte[] createSamplePdf(String... pageTexts) throws IOException {
        try (PDDocument document = new PDDocument()) {
            for (String text : pageTexts) {
                PDPage page = new PDPage();
                document.addPage(page);
                if (text != null && !text.isEmpty()) {
                    try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                        stream.beginText();
                        stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                        stream.newLineAtOffset(50, 700);
                        stream.showText(text);
                        stream.endText();
                    }
                }
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            return baos.toByteArray();
        }
    }

    @Test
    @DisplayName("1. Valid PDF extracts readable text correctly")
    void testValidPdfExtraction() throws IOException {
        String content = "Experienced Java and Spring Boot Software Engineer with AWS skills.";
        byte[] pdfBytes = createSamplePdf(content);
        MockMultipartFile file = new MockMultipartFile("file", "resume.pdf", "application/pdf", pdfBytes);

        String extracted = extractorService.extractText(file);
        assertNotNull(extracted);
        assertTrue(extracted.contains("Java"));
        assertTrue(extracted.contains("Spring Boot"));
    }

    @Test
    @DisplayName("2. Uppercase .PDF filename is accepted")
    void testUppercasePdfExtension() throws IOException {
        String content = "Experienced Python Developer with FastAPI and SQL expertise.";
        byte[] pdfBytes = createSamplePdf(content);
        MockMultipartFile file = new MockMultipartFile("file", "MY_RESUME.PDF", "application/pdf", pdfBytes);

        String extracted = extractorService.extractText(file);
        assertNotNull(extracted);
        assertTrue(extracted.contains("Python"));
    }

    @Test
    @DisplayName("3. Non-PDF extension throws InvalidFileException")
    void testNonPdfExtension() {
        MockMultipartFile file = new MockMultipartFile("file", "resume.docx", "application/octet-stream", "dummy content".getBytes());
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(file));
        assertEquals("Invalid file format. Only PDF documents (.pdf) are supported.", ex.getMessage());
    }

    @Test
    @DisplayName("4. Empty file throws InvalidFileException")
    void testEmptyFile() {
        MockMultipartFile file = new MockMultipartFile("file", "empty.pdf", "application/pdf", new byte[0]);
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(file));
        assertEquals("The uploaded file is empty. Please upload a valid resume PDF.", ex.getMessage());
    }

    @Test
    @DisplayName("5. File size > 5 MB throws InvalidFileException")
    void testFileSizeExceeds5Mb() {
        byte[] largeBytes = new byte[PdfExtractorService.MAX_FILE_SIZE + 1];
        largeBytes[0] = '%';
        largeBytes[1] = 'P';
        largeBytes[2] = 'D';
        largeBytes[3] = 'F';

        MockMultipartFile file = new MockMultipartFile("file", "large.pdf", "application/pdf", largeBytes);
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(file));
        assertEquals("File size exceeds the 5 MB limit. Please upload a smaller PDF.", ex.getMessage());
    }

    @Test
    @DisplayName("6. Invalid magic bytes throws InvalidFileException")
    void testInvalidMagicBytes() {
        byte[] invalidBytes = "This is not a real PDF document at all.".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "fake.pdf", "application/pdf", invalidBytes);
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(file));
        assertEquals("Invalid PDF file. The uploaded file is not a valid PDF document.", ex.getMessage());
    }

    @Test
    @DisplayName("7. Corrupted PDF structure throws PdfParsingException")
    void testCorruptedPdf() {
        byte[] corruptedBytes = "%PDF-1.4 corrupted binary payload that fails parsing completely".getBytes();
        MockMultipartFile file = new MockMultipartFile("file", "corrupt.pdf", "application/pdf", corruptedBytes);
        PdfParsingException ex = assertThrows(PdfParsingException.class, () -> extractorService.extractText(file));
        assertEquals("Unable to parse the PDF file. The file may be corrupted, encrypted, or password-protected.", ex.getMessage());
    }

    @Test
    @DisplayName("8. PDF with < 10 characters throws InvalidFileException")
    void testShortTextPdf() throws IOException {
        byte[] shortPdf = createSamplePdf("Hi");
        MockMultipartFile file = new MockMultipartFile("file", "short.pdf", "application/pdf", shortPdf);
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(file));
        assertEquals("No readable text found in the PDF. Scanned or image-only documents without an embedded text layer are not supported.", ex.getMessage());
    }

    @Test
    @DisplayName("9. Multi-page PDF extracts text across all pages")
    void testMultiPagePdfExtraction() throws IOException {
        byte[] multiPagePdf = createSamplePdf(
                "Page 1: Senior Java Architect with Microservices and Docker experience.",
                "Page 2: Education: B.Tech Computer Science. Certifications: AWS."
        );
        MockMultipartFile file = new MockMultipartFile("file", "twopage.pdf", "application/pdf", multiPagePdf);
        String extracted = extractorService.extractText(file);
        assertTrue(extracted.contains("Senior Java Architect"));
        assertTrue(extracted.contains("Education: B.Tech"));
    }

    @Test
    @DisplayName("10. Password-protected / encrypted PDF throws PdfParsingException")
    void testEncryptedPdfRejected() throws IOException {
        byte[] encryptedBytes;
        try (PDDocument document = new PDDocument()) {
            PDPage page = new PDPage();
            document.addPage(page);
            try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
                stream.beginText();
                stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
                stream.newLineAtOffset(50, 700);
                stream.showText("Confidential resume content for encryption test.");
                stream.endText();
            }
            AccessPermission permission = new AccessPermission();
            StandardProtectionPolicy policy = new StandardProtectionPolicy("ownerSecret", "userSecret", permission);
            policy.setEncryptionKeyLength(128);
            document.protect(policy);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            encryptedBytes = baos.toByteArray();
        }

        MockMultipartFile file = new MockMultipartFile("file", "protected.pdf", "application/pdf", encryptedBytes);
        PdfParsingException ex = assertThrows(PdfParsingException.class, () -> extractorService.extractText(file));
        assertTrue(ex.getMessage().toLowerCase().contains("password-protected"));
    }

    @Test
    @DisplayName("11. Blank/scanned image-only PDF without text layer throws InvalidFileException")
    void testBlankScannedPdfRejected() throws IOException {
        byte[] blankPdf = createSamplePdf("", "");
        MockMultipartFile file = new MockMultipartFile("file", "scanned.pdf", "application/pdf", blankPdf);
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(file));
        assertTrue(ex.getMessage().contains("Scanned or image-only"));
    }

    @Test
    @DisplayName("12. Oversized MultipartFile is rejected before calling getBytes()")
    void testOversizedMultipartRejectedBeforeReadingBytes() {
        MultipartFile oversizedSpy = new MultipartFile() {
            @Override public String getName() { return "file"; }
            @Override public String getOriginalFilename() { return "huge.pdf"; }
            @Override public String getContentType() { return "application/pdf"; }
            @Override public boolean isEmpty() { return false; }
            @Override public long getSize() { return PdfExtractorService.MAX_FILE_SIZE + 1024L; }
            @Override public byte[] getBytes() { throw new AssertionError("getBytes() must not be called for oversized uploads"); }
            @Override public InputStream getInputStream() { return new ByteArrayInputStream(new byte[0]); }
            @Override public void transferTo(File dest) { throw new UnsupportedOperationException(); }
        };

        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(oversizedSpy));
        assertEquals("File size exceeds the 5 MB limit. Please upload a smaller PDF.", ex.getMessage());
    }

    @Test
    @DisplayName("13. Filename sanitization strips traversal paths, backslashes, control chars, and caps length")
    void testFilenameSanitization() {
        assertEquals("resume.pdf", PdfExtractorService.sanitizeFilename("../../secret/resume.pdf"));
        assertEquals("resume.pdf", PdfExtractorService.sanitizeFilename("C:\\Users\\Alice\\Desktop\\resume.pdf"));
        assertEquals("evil.pdf.txt", PdfExtractorService.sanitizeFilename("evil.pdf\u0000.txt"));
        assertEquals("resume.pdf", PdfExtractorService.sanitizeFilename("re\r\nsume.pdf".replace("\r\n", "")));
        assertEquals("", PdfExtractorService.sanitizeFilename(".."));
        assertEquals("", PdfExtractorService.sanitizeFilename(null));

        String longName = "a".repeat(300) + ".pdf";
        String sanitized = PdfExtractorService.sanitizeFilename(longName);
        assertEquals(PdfExtractorService.MAX_FILENAME_LENGTH, sanitized.length());
        assertTrue(sanitized.endsWith(".pdf"));
    }

    @Test
    @DisplayName("14. PDF exceeding MAX_PAGES is rejected cleanly")
    void testExcessivePageCountRejected() throws IOException {
        byte[] tooManyPages;
        try (PDDocument document = new PDDocument()) {
            for (int i = 0; i < PdfExtractorService.MAX_PAGES + 1; i++) {
                document.addPage(new PDPage());
            }
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            document.save(baos);
            tooManyPages = baos.toByteArray();
        }
        MockMultipartFile file = new MockMultipartFile("file", "manypages.pdf", "application/pdf", tooManyPages);
        InvalidFileException ex = assertThrows(InvalidFileException.class, () -> extractorService.extractText(file));
        assertTrue(ex.getMessage().contains(String.valueOf(PdfExtractorService.MAX_PAGES)));
    }

    @Test
    @DisplayName("15. Large valid 10-page resume PDF extracts cleanly and promptly")
    void testLargeValidMultiPagePdfPerformance() throws IOException {
        String[] pages = new String[10];
        for (int i = 0; i < pages.length; i++) {
            pages[i] = "Page " + (i + 1) + ": Senior Java Backend Engineer with Spring Boot, PostgreSQL, Docker, Kubernetes, and AWS experience.";
        }
        byte[] largeValidPdf = createSamplePdf(pages);
        MockMultipartFile file = new MockMultipartFile("file", "long_resume.pdf", "application/pdf", largeValidPdf);

        long startMs = System.nanoTime() / 1_000_000L;
        String extracted = extractorService.extractText(file);
        long elapsedMs = (System.nanoTime() / 1_000_000L) - startMs;

        assertTrue(extracted.contains("Page 1:"));
        assertTrue(extracted.contains("Page 10:"));
        assertTrue(elapsedMs < 5000L, "10-page PDF extraction took unexpectedly long: " + elapsedMs + " ms");
    }

    @Test
    @DisplayName("16. Wrapped text normalization rejoins soft hyphens and split canonical skills without merging unrelated words")
    void testWrappedTextNormalization() {
        assertEquals("Microservices", PdfExtractorService.normalizeWrappedText("Micro\u00AD\nservices"));
        assertEquals("Microservices", PdfExtractorService.normalizeWrappedText("Micro-\nservices"));
        assertEquals("PostgreSQL", PdfExtractorService.normalizeWrappedText("Postgre\nSQL"));
        assertEquals("MySQL, Docker", PdfExtractorService.normalizeWrappedText("My\nSQL, Docker"));
        assertEquals("JavaScript", PdfExtractorService.normalizeWrappedText("Java\u00ADScript"));

        // Must preserve normal word boundaries, standalone skills, section headers, and paragraph breaks
        assertEquals("Java-\nbased", PdfExtractorService.normalizeWrappedText("Java-\nbased"));
        assertEquals("Java\nScript", PdfExtractorService.normalizeWrappedText("Java\nScript"));
        assertEquals("SKILLS\nJava", PdfExtractorService.normalizeWrappedText("SKILLS\nJava"));
        assertEquals("Postgre\n\nSQL", PdfExtractorService.normalizeWrappedText("Postgre\n\nSQL"));
        assertEquals("Post\nMail", PdfExtractorService.normalizeWrappedText("Post\nMail"));
    }

    @Test
    @DisplayName("17. Repeating multi-page headers/footers are suppressed without dropping legitimate skills, bullets, or headings")
    void testRepeatingHeaderFooterSuppression() {
        String page1 = String.join("\n",
                "SYNTHETIC HEADER | Page 1 of 2 | Confidential",
                "PRIYA DEVOPS",
                "SKILLS",
                "Docker, Kubernetes, Linux",
                "Synthetic Footer | Template AWS Reference"
        );
        String page2 = String.join("\n",
                "SYNTHETIC HEADER | Page 2 of 2 | Confidential",
                "EXPERIENCE",
                "DevOps Engineer | Demo Ops | Jan 2023 - Dec 2025",
                "- Operated Docker clusters on Linux.",
                "Synthetic Footer | Template AWS Reference"
        );
        String cleaned = PdfExtractorService.stripRepeatingHeadersAndFooters(java.util.List.of(page1, page2));
        assertFalse(cleaned.contains("SYNTHETIC HEADER"));
        assertFalse(cleaned.contains("Template AWS Reference"));
        assertTrue(cleaned.contains("Docker, Kubernetes, Linux"));
        assertTrue(cleaned.contains("EXPERIENCE"));
        assertTrue(cleaned.contains("- Operated Docker clusters on Linux."));

        // Single-page PDF content is never stripped
        String single = "SYNTHETIC HEADER | Page 1 of 1\nSKILLS\nJava, AWS\nFooter AWS";
        assertEquals(single, PdfExtractorService.stripRepeatingHeadersAndFooters(java.util.List.of(single)));

        // Repeated section headings and bullet lines are never stripped
        String p1 = "SKILLS\nJava, Docker\nEXPERIENCE\n- Built REST APIs with Docker";
        String p2 = "SKILLS\nSQL, Git\nPROJECTS\n- Built REST APIs with Docker";
        String kept = PdfExtractorService.stripRepeatingHeadersAndFooters(java.util.List.of(p1, p2));
        assertTrue(kept.contains("SKILLS"));
        assertTrue(kept.contains("- Built REST APIs with Docker"));
    }

    @Test
    @DisplayName("18. Ligatures and non-breaking spaces normalize cleanly including ALL-CAPS words like CERTIfiCATIONS")
    void testLigatureAndNbspNormalization() {
        assertEquals("CERTIFICATIONS", PdfExtractorService.normalizeWrappedText("CERTIfiCATIONS"));
        assertEquals("CERTIFICATIONS", PdfExtractorService.normalizeWrappedText("CERTI\uFB01CATIONS"));
        assertEquals("Proficient in workflows", PdfExtractorService.normalizeWrappedText("Pro\uFB01cient in work\uFB02ows"));
        assertEquals("Spring Boot", PdfExtractorService.normalizeWrappedText("Spring\u00A0Boot"));
        assertEquals("Office", PdfExtractorService.normalizeWrappedText("O\uFB03ce"));
        assertEquals("OFFICE", PdfExtractorService.normalizeWrappedText("O\uFB03CE"));
        // Mixed-case technical names remain untouched
        assertEquals("DevOps, FastAPI, GitHub", PdfExtractorService.normalizeWrappedText("DevOps, FastAPI, GitHub"));
    }

    @Test
    @DisplayName("19. Employment date ranges split across a single newline rejoin safely without joining unrelated lines")
    void testSplitDateRangeNormalization() {
        assertEquals("Jan 2022 - Dec 2025", PdfExtractorService.normalizeWrappedText("Jan 2022 -\nDec 2025"));
        assertEquals("01/2023 - 12/2025", PdfExtractorService.normalizeWrappedText("01/2023\n- 12/2025"));
        assertEquals("Jan 2022 \u2013 Present", PdfExtractorService.normalizeWrappedText("Jan 2022 \u2013\nPresent"));

        // Must NOT join unrelated lines, blank-line separated dates, bullet lines, or invalid dates
        assertEquals("2020\n2021", PdfExtractorService.normalizeWrappedText("2020\n2021"));
        assertEquals("Jan 2022 -\n\nDec 2025", PdfExtractorService.normalizeWrappedText("Jan 2022 -\n\nDec 2025"));
        assertEquals("Jan 2022\n- Built REST APIs", PdfExtractorService.normalizeWrappedText("Jan 2022\n- Built REST APIs"));
        assertEquals("13/2023\n- 12/2025", PdfExtractorService.normalizeWrappedText("13/2023\n- 12/2025"));
        assertEquals("12/01/2023\n- 12/12/2025", PdfExtractorService.normalizeWrappedText("12/01/2023\n- 12/12/2025"));
    }
}
