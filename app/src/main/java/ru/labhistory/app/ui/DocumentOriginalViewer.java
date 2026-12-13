package ru.labhistory.app.ui;

import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.widget.Toast;

import androidx.core.content.FileProvider;

import java.io.File;

import ru.labhistory.app.R;
import ru.labhistory.app.data.AnalysisDocumentEntity;

final class DocumentOriginalViewer {
    private DocumentOriginalViewer() {
    }

    static boolean hasOriginal(AnalysisDocumentEntity document) {
        return document != null && document.localPath != null
                && !"MANUAL".equals(document.sourceType);
    }

    static void open(Context context, AnalysisDocumentEntity document) {
        if (!hasOriginal(document)) {
            return;
        }
        File file = new File(document.localPath);
        if (!file.isFile()) {
            Toast.makeText(context, R.string.original_missing, Toast.LENGTH_LONG).show();
            return;
        }

        try {
            Uri uri = FileProvider.getUriForFile(context, context.getPackageName() + ".fileprovider", file);
            String mimeType = "PDF".equals(document.sourceType) ? "application/pdf" : "image/*";
            Intent view = new Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, mimeType)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            context.startActivity(Intent.createChooser(view, context.getString(R.string.open_original)));
        } catch (ActivityNotFoundException | IllegalArgumentException | SecurityException error) {
            Toast.makeText(context, R.string.original_open_failed, Toast.LENGTH_LONG).show();
        }
    }
}
