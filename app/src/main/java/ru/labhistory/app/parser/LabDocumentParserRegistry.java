package ru.labhistory.app.parser;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import ru.labhistory.app.importer.LabFormatDetector;

public final class LabDocumentParserRegistry {
    public static final String SCANNED_PAGES_HEADER = "=== Распознанные страницы PDF ===";

    private final List<LabDocumentParser> parsers = Arrays.asList(
            new InvitroDocumentParser(),
            new Lab4uDocumentParser()
    );

    public ParsedAnalysis parse(String labHint, String extractedText) {
        String separator = "\n" + SCANNED_PAGES_HEADER + "\n";
        int split = extractedText == null ? -1 : extractedText.indexOf(separator);
        LabDocumentParser parser = findParser(labHint);
        if (parser == null) {
            parser = findParser(extractedText);
        }
        String detectedLab = LabFormatDetector.detect(join(labHint, extractedText));
        if (split < 0) {
            return parseSection(parser, detectedLab, extractedText);
        }

        ParsedAnalysis structured = parseSection(parser, detectedLab, extractedText.substring(0, split));
        ParsedAnalysis scanned = parseSection(
                parser, detectedLab, extractedText.substring(split + separator.length()));
        List<ParsedResult> results = new ArrayList<>(structured.results);
        results.addAll(scanned.results);
        List<String> warnings = new ArrayList<>(structured.warnings);
        if (scanned.results.isEmpty()) {
            warnings.add("На распознанных страницах PDF не удалось выделить показатели. Проверьте текст.");
        } else {
            warnings.addAll(scanned.warnings);
        }
        return new ParsedAnalysis(structured.labName, results, warnings);
    }

    private ParsedAnalysis parseSection(LabDocumentParser parser, String detectedLab, String text) {
        return parser != null ? parser.parse(text) : LabParserDrafts.parse(detectedLab, text);
    }

    private LabDocumentParser findParser(String text) {
        for (LabDocumentParser parser : parsers) {
            if (parser.supports(text)) {
                return parser;
            }
        }
        return null;
    }

    private String join(String first, String second) {
        String safeFirst = first == null ? "" : first;
        String safeSecond = second == null ? "" : second;
        return safeFirst + "\n" + safeSecond;
    }
}
