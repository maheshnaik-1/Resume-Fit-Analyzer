package com.resumeanalyzer.benchmark;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;

import java.awt.Color;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Deterministic generator for Phase 3.14 synthetic PDF resume fixtures.
 * Uses only fictional identities and zero real personal/contact information.
 */
public final class Phase314FixtureGenerator {

    public static final Path DEFAULT_OUT_DIR = Path.of("src", "test", "resources", "benchmark", "phase314", "pdfs");

    private Phase314FixtureGenerator() {
    }

    public static void generateAll(Path outDir) throws IOException {
        Files.createDirectories(outDir);

        writeSingleColumn(outDir.resolve("pdf01_single_column_java.pdf"));
        writeTwoColumn(outDir.resolve("pdf02_two_column_fullstack.pdf"));
        writeMixedFonts(outDir.resolve("pdf03_mixed_fonts_python.pdf"));
        writeTableLayout(outDir.resolve("pdf04_table_skills_data.pdf"));
        writeMultiPage(outDir.resolve("pdf05_multipage_cloud.pdf"));
        writeDenseSkills(outDir.resolve("pdf06_dense_skills_frontend.pdf"));
        writeEducationAndCerts(outDir.resolve("pdf07_edu_certs_ml.pdf"));
        writeVariedDates(outDir.resolve("pdf08_varied_dates_backend.pdf"));
        writeBrokenWrapping(outDir.resolve("pdf09_broken_wrapping_java.pdf"));
        writeHeadersAndFooters(outDir.resolve("pdf10_headers_footers_devops.pdf"));
        writeUnicodeAndPunctuation(outDir.resolve("pdf11_unicode_punctuation.pdf"));
        writeBlankScanned(outDir.resolve("pdf12_blank_scanned.pdf"));
        writeCorrupted(outDir.resolve("pdf13_corrupted.pdf"));
    }

    private static void drawText(PDPageContentStream cs, PDType1Font font, float size, float x, float y, String text) throws IOException {
        cs.beginText();
        cs.setFont(font, size);
        cs.newLineAtOffset(x, y);
        cs.showText(text);
        cs.endText();
    }

    private static void writeSingleColumn(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = 780;
                drawText(cs, bold, 16, 50, y, "AARAV SAMPLE (FICTIONAL)");
                y -= 18;
                drawText(cs, regular, 10, 50, y, "aarav.sample@example.test | +00 00000 00000 | Example City");
                y -= 28;

                drawText(cs, bold, 12, 50, y, "SUMMARY");
                y -= 16;
                drawText(cs, regular, 10.5f, 50, y, "Backend engineer building scalable Java services and REST APIs.");
                y -= 26;

                drawText(cs, bold, 12, 50, y, "SKILLS");
                y -= 16;
                drawText(cs, regular, 10.5f, 50, y, "Java, Spring Boot, PostgreSQL, Docker, Git, REST API");
                y -= 26;

                drawText(cs, bold, 12, 50, y, "EXPERIENCE");
                y -= 16;
                drawText(cs, bold, 10.5f, 50, y, "Java Backend Engineer | Northwind Example | Jan 2022 - Dec 2025");
                y -= 15;
                drawText(cs, regular, 10.5f, 58, y, "- Built microservices using Spring Boot and PostgreSQL.");
                y -= 15;
                drawText(cs, regular, 10.5f, 58, y, "- Containerized deployments with Docker.");
                y -= 26;

                drawText(cs, bold, 12, 50, y, "EDUCATION");
                y -= 16;
                drawText(cs, regular, 10.5f, 50, y, "B.Tech in Computer Science, Example Institute (2017 - 2021)");
                y -= 26;

                drawText(cs, bold, 12, 50, y, "CERTIFICATIONS");
                y -= 16;
                drawText(cs, regular, 10.5f, 50, y, "- SAA-C03 (Issued 2025)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeTwoColumn(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // Draw sidebar separator
                cs.setStrokingColor(Color.LIGHT_GRAY);
                cs.moveTo(200, 60);
                cs.lineTo(200, 800);
                cs.stroke();

                // Left sidebar (same Y bands as right column to intentionally exercise PDFBox interleaving)
                float ly = 780;
                drawText(cs, bold, 12, 36, ly, "MAYA FICTION");
                ly -= 28;
                drawText(cs, bold, 11, 36, ly, "SKILLS");
                ly -= 16;
                drawText(cs, regular, 10, 36, ly, "React, TypeScript");
                ly -= 14;
                drawText(cs, regular, 10, 36, ly, "Java, Spring Boot");
                ly -= 14;
                drawText(cs, regular, 10, 36, ly, "SQL, Docker, Git");
                ly -= 28;
                drawText(cs, bold, 11, 36, ly, "EDUCATION");
                ly -= 16;
                drawText(cs, regular, 9.5f, 36, ly, "B.Tech in CSE");
                ly -= 14;
                drawText(cs, regular, 9.5f, 36, ly, "Example Univ 2021");

                // Right main column
                float ry = 780;
                drawText(cs, bold, 12, 220, ry, "SUMMARY");
                ry -= 28;
                drawText(cs, regular, 10, 220, ry, "Full Stack Engineer building web apps.");
                ry -= 28;
                drawText(cs, bold, 11, 220, ry, "EXPERIENCE");
                ry -= 16;
                drawText(cs, bold, 10, 220, ry, "React Developer | Fabrikam Demo | Jan 2023 - Dec 2025");
                ry -= 14;
                drawText(cs, regular, 9.5f, 220, ry, "- Built dashboards using React and TypeScript.");
                ry -= 14;
                drawText(cs, regular, 9.5f, 220, ry, "- Developed REST APIs using Java and Spring Boot.");
                ry -= 28;
                drawText(cs, bold, 11, 220, ry, "PROJECTS");
                ry -= 16;
                drawText(cs, regular, 9.5f, 220, ry, "- Deployed portal with Docker and SQL.");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeMixedFonts(Path path) throws IOException {
        PDType1Font hBold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font hOblique = new PDType1Font(Standard14Fonts.FontName.HELVETICA_OBLIQUE);
        PDType1Font times = new PDType1Font(Standard14Fonts.FontName.TIMES_ROMAN);
        PDType1Font courier = new PDType1Font(Standard14Fonts.FontName.COURIER);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                float y = 780;
                drawText(cs, hBold, 18, 50, y, "VIKRAM TESTER (FICTIONAL)");
                y -= 24;
                drawText(cs, hOblique, 9, 50, y, "Python Backend Engineer | Fictional Profile");
                y -= 28;

                drawText(cs, hBold, 14, 50, y, "SKILLS");
                y -= 16;
                drawText(cs, courier, 9, 50, y, "Python3, FastAPI, PostgreSQL, Docker, REST API, Git");
                y -= 26;

                drawText(cs, hBold, 14, 50, y, "EXPERIENCE");
                y -= 18;
                drawText(cs, hBold, 11, 50, y, "Python Developer | Contoso Example | Jan 2023 - Dec 2025");
                y -= 14;
                drawText(cs, times, 10, 50, y, "- Implemented FastAPI endpoints backed by PostgreSQL.");
                y -= 14;
                drawText(cs, times, 10, 50, y, "- Automated CI containers using Docker.");
                y -= 26;

                drawText(cs, hBold, 14, 50, y, "EDUCATION");
                y -= 16;
                drawText(cs, times, 10, 50, y, "B.Tech in Information Technology (2018 - 2022)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeTableLayout(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "ANANYA EXAMPLE (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");

                // Simple 4-row table grid
                float tableTop = 730;
                float rowH = 22;
                float x0 = 50, x1 = 190, x2 = 520;
                String[][] rows = {
                        {"Category", "Technologies"},
                        {"Languages", "Python, SQL"},
                        {"Analytics", "Pandas, Statistics, Excel"},
                        {"Visualization", "Power BI, Data Visualization"}
                };
                cs.setStrokingColor(Color.DARK_GRAY);
                for (int r = 0; r <= rows.length; r++) {
                    float y = tableTop - r * rowH;
                    cs.moveTo(x0, y);
                    cs.lineTo(x2, y);
                    cs.stroke();
                }
                cs.moveTo(x0, tableTop); cs.lineTo(x0, tableTop - rows.length * rowH); cs.stroke();
                cs.moveTo(x1, tableTop); cs.lineTo(x1, tableTop - rows.length * rowH); cs.stroke();
                cs.moveTo(x2, tableTop); cs.lineTo(x2, tableTop - rows.length * rowH); cs.stroke();

                for (int r = 0; r < rows.length; r++) {
                    float ty = tableTop - r * rowH - 15;
                    PDType1Font f = (r == 0) ? bold : regular;
                    drawText(cs, f, 10, x0 + 6, ty, rows[r][0]);
                    drawText(cs, f, 10, x1 + 6, ty, rows[r][1]);
                }

                float y = 610;
                drawText(cs, bold, 12, 50, y, "EDUCATION");
                y -= 18;
                drawText(cs, regular, 10, 50, y, "B.Sc in Statistics, Example College (2020 - 2023)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeMultiPage(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            // Page 1
            PDPage p1 = new PDPage(PDRectangle.A4);
            doc.addPage(p1);
            try (PDPageContentStream cs = new PDPageContentStream(doc, p1)) {
                drawText(cs, bold, 16, 50, 780, "ROHAN CLOUD (FICTIONAL)");
                drawText(cs, bold, 12, 50, 740, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 722, "AWS, Azure, Google Cloud Platform, Docker, K8s, Linux, Git, CI-CD");
                drawText(cs, bold, 12, 50, 686, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 50, 668, "Cloud Engineer | Tailspin Demo | Jan 2022 - Dec 2025");
                drawText(cs, regular, 10.5f, 58, 650, "- Managed Kubernetes clusters across AWS and Azure.");
                drawText(cs, regular, 10.5f, 58, 634, "- Built automated CI/CD pipelines on Linux.");
            }
            // Page 2
            PDPage p2 = new PDPage(PDRectangle.A4);
            doc.addPage(p2);
            try (PDPageContentStream cs = new PDPageContentStream(doc, p2)) {
                drawText(cs, bold, 12, 50, 760, "PROJECTS");
                drawText(cs, regular, 10.5f, 58, 742, "- Migrated internal apps to GCP using Docker.");
                drawText(cs, bold, 12, 50, 706, "EDUCATION");
                drawText(cs, regular, 10.5f, 50, 688, "B.E. in Computer Science, Example University (2017 - 2021)");
                drawText(cs, bold, 12, 50, 652, "CERTIFICATIONS");
                drawText(cs, regular, 10.5f, 50, 634, "- Microsoft Certified: Azure Administrator Associate (2024)");
                drawText(cs, regular, 10.5f, 50, 616, "- Certified Kubernetes Administrator (2025)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeDenseSkills(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "NEHA FRONTEND (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                drawText(cs, regular, 9.5f, 50, 724, "HTML5 | CSS3 | JavaScript | TypeScript | React.js | Next.js | Vue.js |");
                drawText(cs, regular, 9.5f, 50, 710, "Node.js | Express.js | Git | Docker | REST API");
                drawText(cs, bold, 12, 50, 676, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 50, 658, "Frontend Engineer | Acme UI Demo | Jan 2024 - Dec 2025");
                drawText(cs, regular, 10, 58, 640, "- Built React and TypeScript interfaces consuming REST APIs.");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeEducationAndCerts(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "DR. KAVYA MODEL (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 724, "Python, Machine Learning, sklearn, TensorFlow, Pandas, Statistics");
                drawText(cs, bold, 12, 50, 688, "EDUCATION");
                drawText(cs, regular, 10.5f, 50, 670, "M.E. in Data Science, Example University (2021 - 2023)");
                drawText(cs, regular, 10.5f, 50, 652, "B.Tech in Computer Science, Example Institute (2017 - 2021)");
                drawText(cs, bold, 12, 50, 616, "CERTIFICATIONS");
                drawText(cs, regular, 10.5f, 50, 598, "- PMP (Issued 2024)");
                drawText(cs, regular, 10.5f, 50, 580, "- Planning to pursue SAA-C03");
                drawText(cs, regular, 10.5f, 50, 562, "- Certified Kubernetes Administrator (Expired 2023)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeVariedDates(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "ARJUN TIMELINE (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 724, "Java, SQL, Docker");
                drawText(cs, bold, 12, 50, 688, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 50, 670, "Java Software Intern | Demo Corp | Jan 2020 - Dec 2021");
                drawText(cs, bold, 10.5f, 50, 648, "Java Developer | Example A | 01/2022 - 12/2024");
                drawText(cs, bold, 10.5f, 50, 626, "Java Engineer | Example B | Jan 2023 - Dec 2025");
                drawText(cs, regular, 10, 58, 608, "- Built Java backend services with SQL and Docker.");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeBrokenWrapping(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                drawText(cs, bold, 15, 50, 780, "SAMUEL WRAP (FICTIONAL)");
                drawText(cs, bold, 12, 50, 742, "SKILLS");
                // Deliberately wraps compound technology names across separate lines to probe PDF extraction limitations
                drawText(cs, regular, 10.5f, 50, 724, "   Java,   Git,   Docker,   Spring");
                drawText(cs, regular, 10.5f, 50, 709, "Boot,   Postgre");
                drawText(cs, regular, 10.5f, 50, 694, "SQL   ");
                drawText(cs, bold, 12, 50, 660, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 50, 642, "Java Developer | Example Wrap | Jan 2023 - Dec 2025");
                drawText(cs, regular, 10, 58, 624, "- Developed Micro-");
                drawText(cs, regular, 10, 58, 610, "services using Java and Docker.");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeHeadersAndFooters(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            for (int p = 1; p <= 2; p++) {
                PDPage page = new PDPage(PDRectangle.A4);
                doc.addPage(page);
                try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                    // Repeating header
                    drawText(cs, regular, 8, 50, 818, "SYNTHETIC HEADER | Page " + p + " of 2 | Confidential Fixture");

                    if (p == 1) {
                        drawText(cs, bold, 15, 50, 770, "PRIYA DEVOPS (FICTIONAL)");
                        drawText(cs, bold, 12, 50, 734, "SKILLS");
                        drawText(cs, regular, 10.5f, 50, 716, "Docker, Kubernetes, Linux, CI/CD, Git");
                    } else {
                        drawText(cs, bold, 12, 50, 760, "EXPERIENCE");
                        drawText(cs, bold, 10.5f, 50, 742, "DevOps Engineer | Fictional Ops | Jan 2023 - Dec 2025");
                        drawText(cs, regular, 10.5f, 58, 724, "- Operated Docker and Kubernetes clusters on Linux.");
                    }

                    // Repeating footer (intentionally contains unrelated tech token "AWS" inside footer disclaimer)
                    drawText(cs, regular, 8, 50, 32, "Synthetic Footer | Hosted template reference: AWS | Do Not Distribute");
                }
            }
            doc.save(path.toFile());
        }
    }

    private static void writeUnicodeAndPunctuation(Path path) throws IOException {
        PDType1Font bold = new PDType1Font(Standard14Fonts.FontName.HELVETICA_BOLD);
        PDType1Font regular = new PDType1Font(Standard14Fonts.FontName.HELVETICA);
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // WinAnsi-safe Unicode characters: é, •, –, —, ’, ·
                drawText(cs, bold, 15, 50, 780, "REN\u00C9 UNICODE (FICTIONAL)");
                drawText(cs, regular, 10, 50, 762, "R\u00E9sum\u00E9 \u00B7 Senior Java Developer \u2014 Cloud & APIs");
                drawText(cs, bold, 12, 50, 728, "SKILLS");
                drawText(cs, regular, 10.5f, 50, 710, "\u2022 Java \u00B7 Spring Boot \u00B7 PostgreSQL \u00B7 Docker \u00B7 Git");
                drawText(cs, bold, 12, 50, 676, "EXPERIENCE");
                drawText(cs, bold, 10.5f, 50, 658, "Java Developer | Example Caf\u00E9 Labs | Jan 2022 \u2013 Dec 2025");
                drawText(cs, regular, 10, 58, 640, "\u2022 Led the team\u2019s Spring Boot migration to Docker.");
                drawText(cs, bold, 12, 50, 606, "EDUCATION");
                drawText(cs, regular, 10, 50, 588, "B.Tech in Computer Science (2017 \u2013 2021)");
            }
            doc.save(path.toFile());
        }
    }

    private static void writeBlankScanned(Path path) throws IOException {
        try (PDDocument doc = new PDDocument()) {
            PDPage page = new PDPage(PDRectangle.A4);
            doc.addPage(page);
            try (PDPageContentStream cs = new PDPageContentStream(doc, page)) {
                // Draw vector shapes simulating a scanned image page with ZERO embedded text layer
                cs.setNonStrokingColor(new Color(230, 230, 230));
                cs.addRect(50, 200, 495, 580);
                cs.fill();
                cs.setStrokingColor(Color.GRAY);
                cs.addRect(50, 200, 495, 580);
                cs.stroke();
            }
            doc.save(path.toFile());
        }
    }

    private static void writeCorrupted(Path path) throws IOException {
        Files.writeString(path, "%PDF-1.4\n1 0 obj\n<< /Type /Catalog /Corrupted!", StandardCharsets.US_ASCII);
    }

    public static void main(String[] args) throws IOException {
        Path out = args.length > 0 ? Path.of(args[0]) : DEFAULT_OUT_DIR;
        generateAll(out);
        System.out.println("Generated 13 synthetic PDF fixtures in: " + out.toAbsolutePath());
    }
}
