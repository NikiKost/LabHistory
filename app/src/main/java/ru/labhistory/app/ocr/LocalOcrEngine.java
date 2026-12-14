package ru.labhistory.app.ocr;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Collections;
import java.util.Locale;
import java.util.Set;

import com.googlecode.tesseract.android.TessBaseAPI;

import ru.labhistory.app.domain.PhotoCrop;
import ru.labhistory.app.parser.AnalysisDateExtractor;
import ru.labhistory.app.parser.LabDocumentParserRegistry;

public final class LocalOcrEngine {
    private static final int MAX_DECODE_SIDE = 4200;
    private static final int MAX_PDF_RENDER_SIDE = 3400;
    private static final int MAX_PDF_PAGES = 25;
    private static final int MIN_CONFIDENCE = 50;
    private static final int MIN_TEXT_CHARACTERS = 20;
    private static final String[] MODEL_FILES = {"rus.traineddata", "eng.traineddata"};

    private final Context appContext;
    private final PdfTextLayerExtractor pdfTextLayerExtractor;

    public LocalOcrEngine(Context context) {
        appContext = context.getApplicationContext();
        pdfTextLayerExtractor = new PdfTextLayerExtractor(appContext);
    }

    public DocumentRecognitionResult recognize(File source, String sourceType, PhotoCrop crop)
            throws IOException {
        String structuredText = "";
        Long textLayerDate = null;
        Set<Integer> pagesWithText = Collections.emptySet();
        if ("PDF".equals(sourceType)) {
            try {
                PdfTextLayerExtractor.Extraction extraction = pdfTextLayerExtractor.extract(source);
                structuredText = extraction.text.trim();
                textLayerDate = extraction.detectedAnalysisDate;
                if (!structuredText.isEmpty()) {
                    pagesWithText = extraction.pagesWithText;
                    if (pagesWithText.size() == extraction.pageCount) {
                        return new DocumentRecognitionResult(structuredText, textLayerDate);
                    }
                }
            } catch (Exception ignored) {
                // Scans and unsupported PDF layouts continue through local OCR.
            }
        }

        File dataRoot = ensureModels();
        TessBaseAPI tess = new TessBaseAPI();
        if (!tess.init(dataRoot.getAbsolutePath(), "rus+eng")) {
            tess.recycle();
            throw new IOException("Не удалось запустить локальный модуль распознавания");
        }
        tess.setVariable("preserve_interword_spaces", "1");
        tess.setVariable("user_defined_dpi", "300");

        try {
            String recognizedText;
            if ("PDF".equals(sourceType)) {
                recognizedText = recognizePdf(tess, source, pagesWithText);
            } else {
                Bitmap decoded = PhotoBitmapLoader.decode(source, MAX_DECODE_SIDE);
                if (crop != null) {
                    decoded = PhotoBitmapLoader.applyCrop(decoded, crop);
                }
                Bitmap bitmap = ImagePreprocessor.prepareForOcr(decoded, crop == null);
                try {
                    recognizedText = recognizeBitmap(tess, bitmap);
                } finally {
                    bitmap.recycle();
                }
            }
            Long detectedDate = AnalysisDateExtractor.extract(recognizedText);
            if (!structuredText.isEmpty()) {
                recognizedText = recognizedText.trim().isEmpty() ? structuredText
                        : structuredText + "\n\n" + LabDocumentParserRegistry.SCANNED_PAGES_HEADER
                        + "\n" + recognizedText;
            }
            return new DocumentRecognitionResult(
                    recognizedText, textLayerDate != null ? textLayerDate : detectedDate);
        } finally {
            tess.recycle();
        }
    }

    private String recognizePdf(TessBaseAPI tess, File source, Set<Integer> pagesWithText)
            throws IOException {
        StringBuilder text = new StringBuilder();
        try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(
                source,
                ParcelFileDescriptor.MODE_READ_ONLY
        ); PdfRenderer renderer = new PdfRenderer(descriptor)) {
            int scannedPages = 0;
            for (int pageIndex = 0; pageIndex < renderer.getPageCount()
                    && scannedPages < MAX_PDF_PAGES; pageIndex++) {
                if (pagesWithText.contains(pageIndex + 1)) {
                    continue;
                }
                scannedPages++;
                try (PdfRenderer.Page page = renderer.openPage(pageIndex)) {
                    float scale = Math.min(
                            4.5f,
                            (float) MAX_PDF_RENDER_SIDE / Math.max(page.getWidth(), page.getHeight())
                    );
                    int width = Math.max(1, Math.round(page.getWidth() * scale));
                    int height = Math.max(1, Math.round(page.getHeight() * scale));
                    Bitmap rendered = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                    try {
                        rendered.eraseColor(0xFFFFFFFF);
                        page.render(rendered, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                        String pageText = recognizeBitmap(tess, rendered).trim();
                        if (!pageText.isEmpty()) {
                            if (text.length() > 0) {
                                text.append("\n\n");
                            }
                            text.append("--- Страница ").append(pageIndex + 1).append(" ---\n");
                            text.append(pageText);
                        }
                    } finally {
                        rendered.recycle();
                    }
                }
            }
        }
        return text.toString();
    }

    private String recognizeBitmap(TessBaseAPI tess, Bitmap bitmap) {
        OcrPass first = readBitmap(tess, bitmap, TessBaseAPI.PageSegMode.PSM_AUTO);
        String lower = first.text.toLowerCase(Locale.ROOT);
        if (lower.contains("единицы") || lower.contains("ед. изм") || lower.contains("lab4u")) {
            OcrPass table = readBitmap(tess, bitmap, TessBaseAPI.PageSegMode.PSM_SINGLE_BLOCK);
            if (tableScore(table.text) > tableScore(first.text)) {
                return table.text;
            }
        }
        if (first.confidence >= MIN_CONFIDENCE && first.characters >= MIN_TEXT_CHARACTERS) {
            return first.text;
        }
        OcrPass second = readBitmap(tess, bitmap, TessBaseAPI.PageSegMode.PSM_SPARSE_TEXT);
        if (first.characters == 0 || (second.confidence > first.confidence
                && second.characters >= Math.max(MIN_TEXT_CHARACTERS, first.characters))) {
            return second.text;
        }
        return first.text;
    }

    private int tableScore(String text) {
        return new LabDocumentParserRegistry().parse("", text).results.stream()
                .mapToInt(row -> row.rawValue.isEmpty() ? 0 : row.referenceText.isEmpty() ? 1 : 3)
                .sum();
    }

    private OcrPass readBitmap(TessBaseAPI tess, Bitmap bitmap, int pageSegMode) {
        tess.setPageSegMode(pageSegMode);
        tess.setImage(bitmap);
        try {
            String text = tess.getUTF8Text();
            return new OcrPass(text == null ? "" : text, tess.meanConfidence());
        } finally {
            tess.clear();
        }
    }

    private static final class OcrPass {
        final String text;
        final int confidence;
        final long characters;

        OcrPass(String text, int confidence) {
            this.text = text;
            this.confidence = confidence;
            this.characters = text.codePoints().filter(Character::isLetterOrDigit).count();
        }
    }

    private File ensureModels() throws IOException {
        File dataRoot = new File(appContext.getFilesDir(), "tesseract");
        File tessData = new File(dataRoot, "tessdata");
        if (!tessData.exists() && !tessData.mkdirs()) {
            throw new IOException("Не удалось подготовить папку OCR");
        }

        for (String modelName : MODEL_FILES) {
            File destination = new File(tessData, modelName);
            if (destination.isFile() && destination.length() > 1024L * 1024L) {
                continue;
            }
            copyModel(modelName, destination);
        }
        return dataRoot;
    }

    private void copyModel(String modelName, File destination) throws IOException {
        File temporary = new File(destination.getParentFile(), destination.getName() + ".tmp");
        try (InputStream input = appContext.getAssets().open("tessdata/" + modelName);
             FileOutputStream output = new FileOutputStream(temporary)) {
            byte[] buffer = new byte[32 * 1024];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer, 0, read);
            }
        } catch (IOException error) {
            //noinspection ResultOfMethodCallIgnored
            temporary.delete();
            throw error;
        }

        if (destination.exists() && !destination.delete()) {
            //noinspection ResultOfMethodCallIgnored
            temporary.delete();
            throw new IOException("Не удалось заменить модель " + modelName);
        }
        if (!temporary.renameTo(destination)) {
            //noinspection ResultOfMethodCallIgnored
            temporary.delete();
            throw new IOException("Не удалось установить модель " + modelName);
        }
    }
}
