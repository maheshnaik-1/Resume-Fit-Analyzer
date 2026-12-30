package com.resumeanalyzer.service;

import com.resumeanalyzer.exception.InvalidFileException;
import com.resumeanalyzer.exception.PdfParsingException;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;

@Service
public class PdfExtractorService {

    public static final int MAX_FILE_SIZE = 5 * 1024 * 1024; // 5 MB limit (5,242,880 bytes)
    public static final int MAX_PAGES = 50;
    public static final int MAX_FILENAME_LENGTH = 255;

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
            text = stripper.getText(document);
        } catch (InvalidFileException | PdfParsingException e) {
            throw e;
        } catch (Exception e) {
            throw new PdfParsingException("Unable to parse the PDF file. The file may be corrupted, encrypted, or password-protected.", e);
        }

        // 6. Validate Extractable Text Content (>= 10 chars)
        String cleanedText = text != null ? text.trim() : "";
        if (cleanedText.length() < 10) {
            throw new InvalidFileException("No readable text found in the PDF. Scanned or image-only documents without an embedded text layer are not supported.");
        }

        return cleanedText;
    }

    private void validateExtension(String filename) {
        if (filename == null || filename.isEmpty() || !filename.toLowerCase().endsWith(".pdf")) {
            throw new InvalidFileException("Invalid file format. Only PDF documents (.pdf) are supported.");
        }
    }
}
