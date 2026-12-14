package ru.labhistory.app.ocr;

import android.content.Context;

import com.tom_roush.pdfbox.android.PDFBoxResourceLoader;
import com.tom_roush.pdfbox.pdmodel.PDDocument;
import com.tom_roush.pdfbox.pdmodel.PDPage;
import com.tom_roush.pdfbox.text.PDFTextStripper;
import com.tom_roush.pdfbox.text.TextPosition;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import ru.labhistory.app.domain.ReviewResultInput;
import ru.labhistory.app.importer.LabFormatDetector;
import ru.labhistory.app.parser.AnalysisDateExtractor;
import ru.labhistory.app.parser.PdfTableRowAssembler;

final class PdfTextLayerExtractor {
    static final String STRUCTURED_HEADER = "=== Показатели из текстового слоя PDF ===";
    private static final int MIN_RESULT_ROWS = 2;
    private static final int MIN_PAGE_TEXT_CHARACTERS = 40;

    private final Context appContext;

    PdfTextLayerExtractor(Context context) {
        appContext = context.getApplicationContext();
    }

    Extraction extract(File source) throws IOException {
        PDFBoxResourceLoader.init(appContext);
        List<PdfTableRowAssembler.Glyph> glyphs;
        Set<Integer> pagesWithText;
        int pageCount;
        String rawText;
        try (PDDocument document = PDDocument.load(source)) {
            PositionCollector collector = new PositionCollector();
            collector.setSortByPosition(true);
            collector.setSuppressDuplicateOverlappingText(true);
            rawText = collector.getText(document);
            glyphs = collector.glyphs;
            pagesWithText = collector.pagesWithText;
            pageCount = document.getNumberOfPages();
        }

        String labName = LabFormatDetector.detect(rawText);
        boolean invitro = "ИНВИТРО".equals(labName);
        PdfTableRowAssembler assembler = new PdfTableRowAssembler();
        List<ReviewResultInput> rows;
        if ("Lab4U".equals(labName)) {
            Map<Integer, List<PdfTableRowAssembler.Glyph>> byPage = new LinkedHashMap<>();
            for (PdfTableRowAssembler.Glyph glyph : glyphs) {
                byPage.computeIfAbsent(glyph.page, key -> new ArrayList<>()).add(glyph);
            }
            rows = new ArrayList<>();
            Set<Integer> assembledPages = new HashSet<>();
            for (Map.Entry<Integer, List<PdfTableRowAssembler.Glyph>> page : byPage.entrySet()) {
                List<ReviewResultInput> pageRows = assembler.assembleLab4u(page.getValue());
                if (!pageRows.isEmpty()) {
                    rows.addAll(pageRows);
                    assembledPages.add(page.getKey());
                }
            }
            if (!rows.isEmpty()) {
                pagesWithText = assembledPages;
            } else {
                rows = assembler.assemble(glyphs);
            }
        } else {
            rows = assembler.assemble(glyphs, invitro);
            if (invitro && rows.size() < MIN_RESULT_ROWS) {
                rows = assembler.assemble(glyphs);
            }
        }
        if (rows.size() < MIN_RESULT_ROWS || rows.stream().noneMatch(row -> !row.value.isEmpty())) {
            return new Extraction("", AnalysisDateExtractor.extract(rawText), pagesWithText, pageCount);
        }
        return new Extraction(
                toStructuredText(rows, labName),
                AnalysisDateExtractor.extract(rawText),
                pagesWithText,
                pageCount
        );
    }

    private String toStructuredText(List<ReviewResultInput> rows, String labName) {
        StringBuilder text = new StringBuilder(STRUCTURED_HEADER);
        if (!"Не определена".equals(labName)) {
            text.append("\nЛаборатория: ").append(labName);
        }
        for (ReviewResultInput row : rows) {
            text.append("\n\nНазвание: ").append(clean(row.testName));
            text.append("\nЗначение: ").append(clean(row.value));
            text.append("\nЕдиница: ").append(clean(row.unit));
            text.append("\nРеференс: ").append(clean(row.referenceText));
        }
        return text.toString();
    }

    private String clean(String value) {
        return value == null ? "" : value.replaceAll("[\\r\\n]+", " ").trim();
    }

    static final class Extraction {
        final String text;
        final Long detectedAnalysisDate;
        final Set<Integer> pagesWithText;
        final int pageCount;

        Extraction(String text, Long detectedAnalysisDate, Set<Integer> pagesWithText, int pageCount) {
            this.text = text == null ? "" : text;
            this.detectedAnalysisDate = detectedAnalysisDate;
            this.pagesWithText = pagesWithText;
            this.pageCount = pageCount;
        }
    }

    private static final class PositionCollector extends PDFTextStripper {
        final List<PdfTableRowAssembler.Glyph> glyphs = new ArrayList<>();
        final Set<Integer> pagesWithText = new HashSet<>();
        int pageNumber;
        long pageTextCharacters;
        float pageWidth;
        float pageHeight;

        PositionCollector() throws IOException {
            super();
        }

        @Override
        protected void startPage(PDPage page) throws IOException {
            pageNumber++;
            pageTextCharacters = 0;
            pageWidth = page.getCropBox().getWidth();
            pageHeight = page.getCropBox().getHeight();
            super.startPage(page);
        }

        @Override
        protected void processTextPosition(TextPosition position) {
            String unicode = position.getUnicode();
            if (unicode != null && !unicode.isEmpty()) {
                pageTextCharacters += unicode.codePoints().filter(Character::isLetterOrDigit).count();
                if (pageTextCharacters >= MIN_PAGE_TEXT_CHARACTERS) {
                    pagesWithText.add(pageNumber);
                }
                String fontName = "";
                try {
                    fontName = position.getFont().getName().toLowerCase(Locale.ROOT);
                } catch (Exception ignored) {
                    // Font metadata is optional; coordinates and text remain usable.
                }
                glyphs.add(new PdfTableRowAssembler.Glyph(
                        pageNumber,
                        pageWidth,
                        pageHeight,
                        position.getXDirAdj(),
                        position.getYDirAdj(),
                        position.getWidthDirAdj(),
                        position.getHeightDir(),
                        unicode,
                        fontName.contains("bold") || fontName.contains("semibold")
                ));
            }
            super.processTextPosition(position);
        }
    }
}
