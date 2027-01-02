package com.resumeanalyzer.benchmark;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDDocumentInformation;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.apache.pdfbox.pdmodel.graphics.image.LosslessFactory;
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject;

import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Calendar;

/**
 * Deterministic generator for Phase 3.15 PDF compatibility fixtures.
 * Uses only fictional identities and synthetic content (zero real personal data).
 * Generated PDFs are stored under src/test/resources/benchmark/phase315/pdfs/ so
 * tests never depend on host-installed fonts at runtime.
 */
public final class Phase315FixtureGenerator {

    public static final Path DEFAULT_OUT_DIR = Path.of("src", "test", "resources", "benchmark", "phase315", "pdfs");
    private static final Path WINDOWS_ARIAL_TTF = Path.of("C:\\Windows\\Fonts\\arial.ttf");

    private Phase315FixtureGenerator() {
    }

    public static void generateAll(Path outDir) throws IOException {
        Files.createDirectories(outDir);

        writeLandscapeLetter(outDir.resolve("c01_landscape_letter.pdf"));
        writeEmbeddedSubsetFont(outDir.resolve("c02_embedded_subset_font.pdf"));
        writeLigaturesAndUnicode(outDir.resolve("c03_ligatures_unicode.pdf"));
        writeUnusualWhitespace(outDir.resolve("c04_unusual_whitespace.pdf"));
        writeCoordinatePositioned(outDir.resolve("c05_coordinate_positioned.pdf"));
        writeMultiColumnVariedSpacing(outDir.resolve("c06_multicolumn_varied.pdf"));
        writeMixedHeadersFooters3Page(outDir.resolve("c07_mixed_headers_footers_3p.pdf"));
        writeUnconventionalHeadings(outDir.resolve("c08_unconventional_headings.pdf"));
        writeSplitDates(outDir.resolve("c09_split_dates.pdf"));
        writeSymbolSeparatedSkills(outDir.resolve("c10_symbol_separated_skills.pdf"));
        writeMetadataProperties(outDir.resolve("c11_metadata_properties.pdf"));
        writeMixedTextAndImage(outDir.resolve("c12_mixed_text_image.pdf"));
    }

    private static void drawText(PDPageContentStream cs, PDFont font, float size, float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private static PDFont loadSubsetArialOrFallback(PDDocument doc) throws IOException {
        if (Files.exists(WINDOWS_ARIAL_TTF)) {
            return PDType0Font.load(doc, Files.newInputStream(WINDOWS_ARIAL_TTF), true);
        }
        return new PDType1Font(Standard14Fonts.FontName.HELVETICA);
    }

    private static void writeLandscapeLetter(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        PDRectangle landscapeLetter = new PDRectangle(PDRectangle.LETTER.getHeight(), PDRectangle.LETTER.getWidth());
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(landscapeLetter);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 16, 48, 560, "TARA LANDSCAPE (FICTIONAL)");
                drawText(cs, bold, 12, 48, 520, "SKILLS");
                drawText(cs, regular, 10.5f, 48, 502, "Java, Spring Boot, PostgreSQL, Docker, Git, REST API");
                drawText(cs, bold, 12, 48, 466, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 48, 448, "Java Developer | WideView Demo | Jan 2022 - Dec 2025");
                drawText(cs, regular, 10.5f, 56, 430, "- Built REST APIs using Spring Boot and PostgreSQL.");
                drawText(cs, bold, 12, 48, 394, "EDUCATION");
                drawText(cs, regular, 10.5f, 48, 376, "B.Tech in Computer Science (2017 - 2021)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeEmbeddedSubsetFont(Path path) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDFont font = loadSubsetArialOrFallback(doc);
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, font, 16, 50, 780, "KABIR EMBEDDED (FICTIONAL)");
                drawText(cs, font, 12, 50, 742, "SKILLS");
                drawText(cs, font, 10.5f, 50, 724, "Python, FastAPI, PostgreSQL, Docker, Git, Linux");
                drawText(cs, font, 12, 50, 688, "EXPERIENCE");
                drawText(cs, font, 10.5f, 50, 670, "Python Developer | Subset Font Demo | Jan 2023 - Dec 2025");
                drawText(cs, font, 10.5f, 58, 652, "- Built FastAPI services backed by PostgreSQL.");
                drawText(cs, font, 12, 50, 616, "EDUCATION");
                drawText(cs, font, 10.5f, 50, 598, "B.Tech in Information Technology (2018 - 2022)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeLigaturesAndUnicode(Path path) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDFont font = loadSubsetArialOrFallback(doc);
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // Uses Unicode ligatures (ﬁ, ﬂ, ﬃ) and non-breaking spaces (\u00A0)
                drawText(cs, font, 15, 50, 780, "ELENA LIGATURE (FICTIONAL)");
                drawText(cs, font, 12, 50, 742, "SKILLS");
                drawText(cs, font, 10.5f, 50, 724, "Java, Spring\u00A0Boot, Docker, Data\u00A0Visualization, Git");
                drawText(cs, font, 12, 50, 688, "EXPERIENCE");
                drawText(cs, font, 10.5f, 50, 670, "Java Developer | E\uFB03cient Systems | Jan 2022 \u2013 Dec 2025");
                drawText(cs, font, 10.5f, 58, 652, "\u2022 Pro\uFB01cient in automated CI/CD work\uFB02ows and Spring\u00A0Boot.");
                drawText(cs, font, 12, 50, 616, "CERTI\uFB01CATIONS");
                drawText(cs, font, 10.5f, 50, 598, "- SAA-C03 (Issued 2025)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeUnusualWhitespace(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "   OMAR   SPACE   (FICTIONAL)   ");
                drawText(cs, bold, 12, 50, 742, "   TECHNICAL   SKILLS   ");
                drawText(cs, regular, 10.5f, 50, 722, "   Java,    Spring   Boot,    Postgre  SQL,    Docker,    Git   ");
                drawText(cs, bold, 12, 50, 668, "   EXPERIENCE   ");
                drawText(cs, bold, 10.5f, 50, 648, "   Java   Developer  |  Whitespace Demo  |  Jan 2022 - Dec 2025   ");
                drawText(cs, regular, 10.5f, 58, 628, "  -  Built   services   with   Docker   and   Spring   Boot.  ");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeCoordinatePositioned(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // Absolute X/Y coordinate positioning simulating Canva/Figma export
                drawText(cs, bold, 15, 50, 780, "SORA");
                drawText(cs, bold, 15, 100, 780, "COORDS");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 722, "React");
                drawText(cs, regular, 10.5f, 110, 722, "TypeScript");
                drawText(cs, regular, 10.5f, 195, 722, "Node.js");
                drawText(cs, regular, 10.5f, 260, 722, "Express.js");
                drawText(cs, regular, 10.5f, 340, 722, "Docker");
                drawText(cs, regular, 10.5f, 400, 722, "Git");
                drawText(cs, bold, 12, 50, 686, "EDUCATION");
                drawText(cs, regular, 10.5f, 50, 666, "B.Tech");
                drawText(cs, regular, 10.5f, 95, 666, "in");
                drawText(cs, regular, 10.5f, 110, 666, "Computer");
                drawText(cs, regular, 10.5f, 165, 666, "Science");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeMultiColumnVariedSpacing(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // 3-column grid with staggered baselines
                drawText(cs, bold, 15, 40, 785, "ZARA GRID (FICTIONAL)");

                drawText(cs, bold, 11, 40, 745, "SKILLS");
                drawText(cs, regular, 9.5f, 40, 728, "Java, SQL");
                drawText(cs, regular, 9.5f, 40, 712, "Docker, Git");

                drawText(cs, bold, 11, 200, 745, "EXPERIENCE");
                drawText(cs, regular, 9.5f, 200, 728, "Java Engineer | Grid Demo");
                drawText(cs, regular, 9.5f, 200, 712, "Jan 2022 - Dec 2025");

                drawText(cs, bold, 11, 400, 745, "EDUCATION");
                drawText(cs, regular, 9.5f, 400, 728, "B.E. in CSE");
                drawText(cs, regular, 9.5f, 400, 712, "2017 - 2021");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeMixedHeadersFooters3Page(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            for (int p = 1; p <= 3; p++) {
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    // Repeating header containing template distraction token "Azure"
                    drawText(cs, regular, 8, 50, 818, "FICTIONAL RESUME | Page " + p + " of 3 | Template Ref: Azure");

                    if (p == 1) {
                        drawText(cs, bold, 15, 50, 770, "DEVIKA CLOUD (FICTIONAL)");
                        drawText(cs, bold, 12, 50, 734, "SKILLS");
                        drawText(cs, regular, 10.5f, 50, 716, "AWS, Docker, Kubernetes, Linux, Git");
                        drawText(cs, regular, 9.5f, 50, 42, "Unique Note Page One: Portfolio Available");
                    } else if (p == 2) {
                        drawText(cs, bold, 12, 50, 760, "EXPERIENCE");
                        drawText(cs, bold, 10.5f, 50, 742, "Cloud Engineer | Demo Ops | Jan 2022 - Dec 2025");
                        drawText(cs, regular, 10.5f, 58, 724, "- Operated Kubernetes clusters on AWS.");
                        drawText(cs, regular, 9.5f, 50, 42, "Unique Achievement: Cloud Prize 2024");
                    } else {
                        drawText(cs, bold, 12, 50, 760, "EDUCATION");
                        drawText(cs, regular, 10.5f, 50, 742, "B.Tech in Computer Science (2017 - 2021)");
                        drawText(cs, bold, 12, 50, 706, "CERTIFICATIONS");
                        drawText(cs, regular, 10.5f, 50, 688, "- CKA (Issued 2025)");
                        drawText(cs, regular, 9.5f, 50, 42, "References available on request.");
                    }
                }
            }
            doc.save(path.toFile());
        }
    }

    private static void writeUnconventionalHeadings(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "NIKHIL CASE (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "tEcHnIcAl sKiLlS:");
                drawText(cs, regular, 10.5f, 50, 724, "Java, Spring Boot, SQL, Docker, Git");
                drawText(cs, bold, 12, 50, 688, "Work history");
                drawText(cs, bold, 10.5f, 50, 670, "Java Developer | Mixed Case Demo | Jan 2023 - Dec 2025");
                drawText(cs, bold, 12, 50, 634, "Academic Background");
                drawText(cs, regular, 10.5f, 50, 616, "B.E. in Computer Science (2018 - 2022)");
                drawText(cs, bold, 12, 50, 580, "Certifications & Licenses");
                drawText(cs, regular, 10.5f, 50, 562, "- PMP (Issued 2024)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeSplitDates(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "MEERA SPLITDATE (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 724, "Java, Python, SQL, Docker");
                drawText(cs, bold, 12, 50, 688, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 50, 670, "Java Developer | Demo Alpha");
                drawText(cs, regular, 10.5f, 50, 654, "Jan 2022 -");
                drawText(cs, regular, 10.5f, 50, 640, "Dec 2025");
                drawText(cs, bold, 10.5f, 50, 614, "Python Engineer | Demo Beta");
                drawText(cs, regular, 10.5f, 50, 598, "01/2023");
                drawText(cs, regular, 10.5f, 50, 584, "- 12/2025");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeSymbolSeparatedSkills(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "RIYA SYMBOLS (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 724, "Java\u2022Spring Boot / PostgreSQL; Docker | Kubernetes, Git \u00B7 REST API ~ CI/CD");
                drawText(cs, bold, 12, 50, 688, "EDUCATION");
                drawText(cs, regular, 10.5f, 50, 670, "B.Tech in Computer Science (2019 - 2023)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeMetadataProperties(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            doc.setVersion(1.7f);
            PDDocumentInformation info = doc.getDocumentInformation();
            info.setTitle("Fictional Resume Template - AWS Azure GCP");
            info.setAuthor("Template Generator");
            info.setSubject("Kubernetes Metadata Only");
            info.setKeywords("AWS, Azure, GCP, Kubernetes, Terraform, Kafka");
            info.setCreationDate(Calendar.getInstance());

            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "ADITYA META (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 724, "Java, SQL, Git");
                drawText(cs, bold, 12, 50, 688, "EDUCATION");
                drawText(cs, regular, 10.5f, 50, 670, "B.Tech in Computer Science (2020 - 2024)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeMixedTextAndImage(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);

            // Synthetic avatar/banner raster image (no OCR expected)
            BufferedImage img = new BufferedImage(80, 80, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = img.createGraphics();
            g.setColor(new Color(45, 95, 165));
            g.fillRect(0, 0, 80, 80);
            g.setColor(Color.WHITE);
            g.fillOval(22, 16, 36, 36);
            g.dispose();
            PDImageXObject pdImg = LosslessFactory.createFromImage(doc, img);

            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                cs.drawImage(pdImg, 460, 720, 70, 70);
                drawText(cs, bold, 15, 50, 770, "LEELA MIXED (FICTIONAL)");
                drawText(cs, bold, 12, 50, 734, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 716, "Java, SQL, Docker, Git");
                drawText(cs, bold, 12, 50, 680, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 50, 662, "Java Developer | Mixed Media Demo | Jan 2023 - Dec 2025");
                drawText(cs, bold, 12, 50, 626, "EDUCATION");
                drawText(cs, regular, 10.5f, 50, 608, "B.Tech in CSE (2018 - 2022)");
            }
            doc.save(path.toFile());
        }
    }

    public static void main(String[] args) throws IOException {
        Path out = args.length > 0 ? Path.of(args[0]) : DEFAULT_OUT_DIR;
        generateAll(out);
        System.out.println("Generated 12 Phase 3.15 PDF compatibility fixtures in: " + out.toAbsolutePath());
    }
}
