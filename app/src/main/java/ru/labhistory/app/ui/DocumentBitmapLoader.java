package ru.labhistory.app.ui;

import android.graphics.Bitmap;
import android.graphics.pdf.PdfRenderer;
import android.os.ParcelFileDescriptor;

import java.io.File;
import java.io.IOException;

import ru.labhistory.app.ocr.PhotoBitmapLoader;

final class DocumentBitmapLoader {
    private DocumentBitmapLoader() {
    }

    static Bitmap loadPreview(File source, String sourceType, int maxSide) throws IOException {
        if ("PDF".equals(sourceType)) {
            return renderFirstPdfPage(source, maxSide);
        }
        return PhotoBitmapLoader.decode(source, maxSide);
    }

    private static Bitmap renderFirstPdfPage(File source, int maxSide) throws IOException {
        try (ParcelFileDescriptor descriptor = ParcelFileDescriptor.open(
                source,
                ParcelFileDescriptor.MODE_READ_ONLY
        ); PdfRenderer renderer = new PdfRenderer(descriptor)) {
            if (renderer.getPageCount() == 0) {
                throw new IOException("PDF не содержит страниц");
            }
            try (PdfRenderer.Page page = renderer.openPage(0)) {
                float scale = Math.min(
                        2.5f,
                        (float) maxSide / Math.max(page.getWidth(), page.getHeight())
                );
                int width = Math.max(1, Math.round(page.getWidth() * scale));
                int height = Math.max(1, Math.round(page.getHeight() * scale));
                Bitmap bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
                bitmap.eraseColor(0xFFFFFFFF);
                page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);
                return bitmap;
            }
        }
    }
}
