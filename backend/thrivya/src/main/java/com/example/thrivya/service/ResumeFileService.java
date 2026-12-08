
package com.example.thrivya.service;

import lombok.RequiredArgsConstructor;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.text.PDFTextStripper;
import org.apache.poi.hwpf.HWPFDocument;
import org.apache.poi.hwpf.extractor.WordExtractor;
import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.extractor.XWPFWordExtractor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ResumeFileService {

    @Value("${thrivya.upload.resume-directory:uploads/resumes}")
    private String uploadDirectory;

    private static final Set<String> ALLOWED_EXTENSIONS = Set.of(
            ".pdf",
            ".docx",
            ".doc"
    );

    private static final Set<String> ALLOWED_CONTENT_TYPES = Set.of(
            "application/pdf",
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
            "application/msword",
            "application/octet-stream",
            "application/zip"
    );

    private static final Pattern URL_PATTERN = Pattern.compile(
            "(?i)https?://[^\\s<>\"']+"
    );

    private static final Pattern SECTION_HEADING_PATTERN = Pattern.compile(
            "(?i)^(summary|professional summary|career objective|objective|" +
                    "skills|technical skills|core skills|projects|academic projects|" +
                    "experience|work experience|professional experience|internship|" +
                    "education|certifications?|licenses?|achievements?|awards?|" +
                    "publications?|languages|activities|positions of responsibility|" +
                    "volunteer experience|interests|technical expertise|profile|" +
                    "contact|research|coursework|training)(\\s*[:|])?$"
    );

    public StoredResume saveAndExtract(MultipartFile file) {
        validateFile(file);

        Path targetPath = null;

        try {
            Path uploadPath = Paths.get(uploadDirectory)
                    .toAbsolutePath()
                    .normalize();

            Files.createDirectories(uploadPath);

            String originalFileName = getSafeOriginalFileName(
                    file.getOriginalFilename()
            );

            String extension = getExtension(originalFileName);

            String storedFileName = UUID.randomUUID() + extension;

            targetPath = uploadPath.resolve(storedFileName)
                    .normalize();

            if (!targetPath.startsWith(uploadPath)) {
                throw new IllegalArgumentException(
                        "Invalid file path"
                );
            }

            try (InputStream inputStream = file.getInputStream()) {
                Files.copy(inputStream, targetPath);
            }

            String extractedText = extractText(
                    targetPath,
                    extension
            );

            return new StoredResume(
                    originalFileName,
                    storedFileName,
                    targetPath.toString(),
                    file.getContentType(),
                    extractedText
            );

        } catch (IOException exception) {
            deleteFileQuietly(targetPath);

            throw new IllegalStateException(
                    "Unable to save or read resume",
                    exception
            );

        } catch (RuntimeException exception) {
            deleteFileQuietly(targetPath);
            throw exception;
        }
    }

    private void validateFile(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException(
                    "Please select a resume file"
            );
        }

        String originalFileName = getSafeOriginalFileName(
                file.getOriginalFilename()
        );

        String extension = getExtension(originalFileName);

        if (!ALLOWED_EXTENSIONS.contains(extension)) {
            throw new IllegalArgumentException(
                    "Only PDF, DOC, or DOCX resume files are allowed"
            );
        }

        String contentType = file.getContentType();

        if (contentType != null && !contentType.isBlank()) {
            contentType = contentType
                    .toLowerCase(Locale.ROOT)
                    .trim();

            if (!ALLOWED_CONTENT_TYPES.contains(contentType)) {
                throw new IllegalArgumentException(
                        "Unsupported resume content type"
                );
            }
        }

        validateFileSignature(file, extension);
    }

    private void validateFileSignature(
            MultipartFile file,
            String extension
    ) {
        try (InputStream inputStream = file.getInputStream()) {
            byte[] header = inputStream.readNBytes(8);

            boolean valid;

            switch (extension) {
                case ".pdf":
                    valid = header.length >= 5
                            && header[0] == '%'
                            && header[1] == 'P'
                            && header[2] == 'D'
                            && header[3] == 'F'
                            && header[4] == '-';
                    break;

                case ".docx":
                    valid = header.length >= 4
                            && header[0] == 'P'
                            && header[1] == 'K';
                    break;

                case ".doc":
                    valid = header.length >= 8
                            && (header[0] & 0xFF) == 0xD0
                            && (header[1] & 0xFF) == 0xCF
                            && (header[2] & 0xFF) == 0x11
                            && (header[3] & 0xFF) == 0xE0
                            && (header[4] & 0xFF) == 0xA1
                            && (header[5] & 0xFF) == 0xB1
                            && (header[6] & 0xFF) == 0x1A
                            && (header[7] & 0xFF) == 0xE1;
                    break;

                default:
                    valid = false;
            }

            if (!valid) {
                throw new IllegalArgumentException(
                        "The uploaded file does not match its file extension"
                );
            }

        } catch (IOException exception) {
            throw new IllegalArgumentException(
                    "Unable to validate resume file",
                    exception
            );
        }
    }

    private String extractText(
            Path filePath,
            String extension
    ) throws IOException {

        switch (extension.toLowerCase(Locale.ROOT)) {
            case ".pdf":
                return extractPdfText(filePath);

            case ".docx":
                return extractDocxText(filePath);

            case ".doc":
                return extractDocText(filePath);

            default:
                throw new IllegalArgumentException(
                        "Unsupported resume file format"
                );
        }
    }

    private String extractPdfText(Path filePath)
            throws IOException {

        try (PDDocument document =
                     Loader.loadPDF(filePath.toFile())) {

            PDFTextStripper stripper = new PDFTextStripper();

            /*
             * Sort text using its position on the page.
             * This generally improves reading order.
             */
            stripper.setSortByPosition(true);

            /*
             * Preserve paragraph and page boundaries.
             */
            stripper.setLineSeparator("\n");
            stripper.setParagraphEnd("\n");
            stripper.setPageStart("");
            stripper.setPageEnd("\n\f\n");
            stripper.setWordSeparator(" ");

            String extractedText = stripper.getText(document);

            /*
             * Remove repeated page headers and footers
             * before performing general text cleaning.
             */
            extractedText = removeRepeatedPageHeadersAndFooters(
                    extractedText
            );

            return cleanText(extractedText);
        }
    }

    private String extractDocxText(Path filePath)
            throws IOException {

        try (
                InputStream inputStream =
                        Files.newInputStream(filePath);

                XWPFDocument document =
                        new XWPFDocument(inputStream);

                XWPFWordExtractor extractor =
                        new XWPFWordExtractor(document)
        ) {
            /*
             * POI extracts paragraphs, tables, and other
             * supported DOCX text content.
             */
            String extractedText = extractor.getText();

            return cleanText(extractedText);
        }
    }

    private String extractDocText(Path filePath)
            throws IOException {

        try (
                InputStream inputStream =
                        Files.newInputStream(filePath);

                HWPFDocument document =
                        new HWPFDocument(inputStream);

                WordExtractor extractor =
                        new WordExtractor(document)
        ) {
            String extractedText = extractor.getText();

            return cleanText(extractedText);
        }
    }

    /*
     * Removes repeated lines that appear near the top
     * or bottom of multiple PDF pages.
     *
     * Only boundary lines are considered, so repeated
     * words inside the resume body are not removed.
     */
    private String removeRepeatedPageHeadersAndFooters(
            String extractedText
    ) {
        if (extractedText == null
                || extractedText.isBlank()
                || !extractedText.contains("\f")) {
            return extractedText;
        }

        String[] pages = extractedText.split("\\f", -1);

        List<List<String>> pageLines = new ArrayList<>();

        Map<String, Integer> boundaryFrequency =
                new HashMap<>();

        for (String page : pages) {
            List<String> lines = new ArrayList<>(
                    List.of(page.split("\\R", -1))
            );

            pageLines.add(lines);

            Set<Integer> boundaryIndices =
                    getBoundaryLineIndices(lines);

            Set<String> countedOnPage =
                    new LinkedHashSet<>();

            for (Integer index : boundaryIndices) {
                String key = normalizeHeaderFooterKey(
                        lines.get(index)
                );

                if (!key.isBlank()
                        && countedOnPage.add(key)) {
                    boundaryFrequency.merge(
                            key,
                            1,
                            Integer::sum
                    );
                }
            }
        }

        Set<String> repeatedLines = new LinkedHashSet<>();

        for (Map.Entry<String, Integer> entry
                : boundaryFrequency.entrySet()) {

            if (entry.getValue() >= 2) {
                repeatedLines.add(entry.getKey());
            }
        }

        StringBuilder result = new StringBuilder();

        for (int pageIndex = 0;
             pageIndex < pageLines.size();
             pageIndex++) {

            List<String> lines =
                    pageLines.get(pageIndex);

            Set<Integer> boundaryIndices =
                    getBoundaryLineIndices(lines);

            List<String> cleanedPageLines =
                    new ArrayList<>();

            for (int lineIndex = 0;
                 lineIndex < lines.size();
                 lineIndex++) {

                String line = lines.get(lineIndex);

                boolean repeatedBoundaryLine =
                        boundaryIndices.contains(lineIndex)
                                && repeatedLines.contains(
                                normalizeHeaderFooterKey(line)
                        );

                if (!repeatedBoundaryLine) {
                    cleanedPageLines.add(line);
                }
            }

            if (result.length() > 0) {
                result.append("\n\n");
            }

            result.append(
                    String.join("\n", cleanedPageLines)
            );
        }

        return result.toString();
    }

    /*
     * Identifies the first two and last two non-empty
     * lines on a page as possible header/footer lines.
     */
    private Set<Integer> getBoundaryLineIndices(
            List<String> lines
    ) {
        Set<Integer> indices = new LinkedHashSet<>();

        int firstCount = 0;

        for (int i = 0; i < lines.size(); i++) {
            if (!lines.get(i).isBlank()) {
                indices.add(i);
                firstCount++;

                if (firstCount >= 2) {
                    break;
                }
            }
        }

        int lastCount = 0;

        for (int i = lines.size() - 1; i >= 0; i--) {
            if (!lines.get(i).isBlank()) {
                indices.add(i);
                lastCount++;

                if (lastCount >= 2) {
                    break;
                }
            }
        }

        return indices;
    }

    /*
     * Normalizes a possible header/footer line for
     * comparison across pages.
     */
    private String normalizeHeaderFooterKey(String line) {
        if (line == null) {
            return "";
        }

        return line
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\d+", "#")
                .replaceAll("\\s+", " ")
                .trim();
    }

    /*
     * General text-cleaning pipeline.
     */
    private String cleanText(String text) {
        if (text == null || text.isBlank()) {
            return "";
        }

        /*
         * Normalize Unicode and common invisible characters.
         */
        text = Normalizer.normalize(
                text,
                Normalizer.Form.NFC
        );

        text = text
                .replace('\u00A0', ' ')
                .replace('\u2007', ' ')
                .replace('\u202F', ' ')
                .replace("\u200B", "")
                .replace("\u200C", "")
                .replace("\u200D", "")
                .replace("\uFEFF", "")
                .replace("\u00AD", "");

        /*
         * Normalize Windows, Unix, and old Mac line endings.
         */
        text = text
                .replace("\r\n", "\n")
                .replace("\r", "\n");

        /*
         * Join words split by a hyphen at a line ending.
         *
         * Example:
         * cyber-
         * security
         *
         * becomes:
         * cybersecurity
         */
        text = text.replaceAll(
                "(?<=\\p{L})-[ \\t]*\\n[ \\t]*(?=\\p{Ll})",
                ""
        );

        /*
         * Correct malformed URLs before line processing.
         */
        text = normalizeUrls(text);

        /*
         * Normalize each line separately.
         * Do not join every line into one paragraph:
         * that can merge unrelated resume columns.
         */
        String[] lines = text.split("\n", -1);

        List<String> cleanedLines = new ArrayList<>();

        int consecutiveBlankLines = 0;

        for (String line : lines) {
            line = line
                    .replace("\t", " ")
                    .replaceAll("[\\x0B\\x0C]+", " ")
                    .replaceAll("[ ]{2,}", " ")
                    .trim();

            /*
             * Remove remaining control characters,
             * but retain readable text and whitespace.
             */
            line = line.replaceAll(
                    "[\\p{Cc}&&[^\\n\\t]]",
                    ""
            );

            if (line.isBlank()) {
                consecutiveBlankLines++;

                if (consecutiveBlankLines <= 2) {
                    cleanedLines.add("");
                }

                continue;
            }

            consecutiveBlankLines = 0;

            /*
             * Add spacing around known section headings
             * while preserving the original heading text.
             */
            if (isSectionHeading(line)
                    && !cleanedLines.isEmpty()
                    && !cleanedLines.get(
                    cleanedLines.size() - 1
            ).isBlank()) {

                cleanedLines.add("");
            }

            cleanedLines.add(line);

            if (isSectionHeading(line)) {
                cleanedLines.add("");
            }
        }

        return String.join("\n", cleanedLines)
                .replaceAll("\\n{3,}", "\n\n")
                .trim();
    }

    private boolean isSectionHeading(String line) {
        if (line == null || line.isBlank()) {
            return false;
        }

        String normalized = line
                .replaceAll("^[#\\-•*\\s]+", "")
                .replaceAll("[:|\\s]+$", "")
                .trim();

        return SECTION_HEADING_PATTERN
                .matcher(normalized)
                .matches();
    }

    /*
     * Normalizes malformed URLs without changing
     * ordinary text around them.
     */
    private String normalizeUrls(String text) {
        Matcher matcher = URL_PATTERN.matcher(text);

        StringBuffer result = new StringBuffer();

        while (matcher.find()) {
            String matchedUrl = matcher.group();

            String trailingCharacters = "";

            /*
             * Keep punctuation outside the URL.
             */
            while (!matchedUrl.isEmpty()
                    && isTrailingUrlPunctuation(
                    matchedUrl.charAt(
                            matchedUrl.length() - 1
                    )
            )) {

                trailingCharacters =
                        matchedUrl.charAt(
                                matchedUrl.length() - 1
                        ) + trailingCharacters;

                matchedUrl = matchedUrl.substring(
                        0,
                        matchedUrl.length() - 1
                );
            }

            String normalizedUrl =
                    normalizeSingleUrl(matchedUrl);

            matcher.appendReplacement(
                    result,
                    Matcher.quoteReplacement(
                            normalizedUrl + trailingCharacters
                    )
            );
        }

        matcher.appendTail(result);

        return result.toString();
    }

    private String normalizeSingleUrl(String url) {
        if (url == null || url.isBlank()) {
            return url;
        }

        String normalized = url.trim();

        /*
         * Remove duplicated protocol prefixes.
         *
         * Example:
         * https://https://example.com
         *
         * becomes:
         * https://example.com
         */
        normalized = normalized.replaceAll(
                "(?i)^(https?://)(?:https?://)+",
                "$1"
        );

        /*
         * Correct duplicated host/protocol segments.
         *
         * Example:
         * https://github.com/https://github.com/user
         *
         * becomes:
         * https://github.com/user
         */
        Pattern duplicateHostPattern = Pattern.compile(
                "(?i)^(https?://)([^/]+)/(?:https?://)?\\2/"
        );

        Matcher matcher =
                duplicateHostPattern.matcher(normalized);

        if (matcher.find()) {
            normalized = matcher.replaceFirst("$1$2/");
        }

        return normalized;
    }

    private boolean isTrailingUrlPunctuation(char character) {
        return ".,;:!?)]}".indexOf(character) >= 0;
    }

    private String getSafeOriginalFileName(
            String originalFileName
    ) {
        if (originalFileName == null
                || originalFileName.isBlank()) {
            return "resume";
        }

        /*
         * Replace Windows separators before extracting
         * the filename, even if the server runs on Linux.
         */
        String normalized = originalFileName
                .replace('\\', '/');

        int lastSlash = normalized.lastIndexOf('/');

        String safeName = normalized.substring(
                lastSlash + 1
        );

        if (safeName.isBlank()) {
            return "resume";
        }

        return safeName;
    }

    private String getExtension(String fileName) {
        if (fileName == null || fileName.isBlank()) {
            return "";
        }

        int index = fileName.lastIndexOf('.');

        if (index < 0) {
            return "";
        }

        return fileName.substring(index)
                .toLowerCase(Locale.ROOT);
    }

    /**
     * Deletes a newly uploaded resume file when downstream extraction or
     * database persistence fails. The path is constrained to the configured
     * resume-upload directory so a bad stored path cannot delete arbitrary
     * files.
     */
    public void deleteStoredResume(StoredResume storedResume) {
        if (storedResume == null
                || storedResume.filePath() == null
                || storedResume.filePath().isBlank()) {
            return;
        }

        try {
            Path uploadPath = Paths.get(uploadDirectory)
                    .toAbsolutePath()
                    .normalize();

            Path storedPath = Paths.get(storedResume.filePath())
                    .toAbsolutePath()
                    .normalize();

            if (storedPath.startsWith(uploadPath)) {
                deleteFileQuietly(storedPath);
            }
        } catch (RuntimeException ignored) {
            // Preserve the original upload/extraction exception.
        }
    }

    private void deleteFileQuietly(Path filePath) {
        if (filePath == null) {
            return;
        }

        try {
            Files.deleteIfExists(filePath);
        } catch (IOException ignored) {
            // Do not hide the original exception.
        }
    }

    public record StoredResume(
            String originalFileName,
            String storedFileName,
            String filePath,
            String contentType,
            String extractedText
    ) {
    }
}
