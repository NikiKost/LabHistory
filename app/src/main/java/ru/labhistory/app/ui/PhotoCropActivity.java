package ru.labhistory.app.ui;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.os.Bundle;
import android.view.View;
import android.widget.Toast;

import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowCompat;
import androidx.core.view.WindowInsetsCompat;

import java.io.File;
import java.io.IOException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import ru.labhistory.app.R;
import ru.labhistory.app.data.AnalysisDocumentEntity;
import ru.labhistory.app.data.AnalysisRepository;
import ru.labhistory.app.databinding.ActivityPhotoCropBinding;
import ru.labhistory.app.domain.PhotoCrop;
import ru.labhistory.app.ocr.PhotoBitmapLoader;

public final class PhotoCropActivity extends SecureActivity {
    private static final String DOCUMENT_ID = "photo_document_id";
    private static final String BOUNDS = "crop_bounds";
    private static final String ROTATION = "crop_rotation";
    private static final int PREVIEW_MAX_SIDE = 1800;

    private final ExecutorService previewExecutor = Executors.newSingleThreadExecutor();
    private ActivityPhotoCropBinding binding;
    private Bitmap preview;

    static Intent createIntent(Context context, long documentId) {
        return new Intent(context, PhotoCropActivity.class).putExtra(DOCUMENT_ID, documentId);
    }

    static PhotoCrop readCrop(Bundle data) {
        if (data == null) {
            return null;
        }
        float[] bounds = data.getFloatArray(BOUNDS);
        if (bounds == null || bounds.length != 4) {
            return null;
        }
        return new PhotoCrop(data.getInt(ROTATION), bounds[0], bounds[1], bounds[2], bounds[3]);
    }

    private static void writeCrop(Bundle data, PhotoCrop crop) {
        data.putInt(ROTATION, crop.quarterTurns);
        data.putFloatArray(BOUNDS, new float[]{crop.left, crop.top, crop.right, crop.bottom});
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        WindowCompat.setDecorFitsSystemWindows(getWindow(), false);
        binding = ActivityPhotoCropBinding.inflate(getLayoutInflater());
        setContentView(binding.getRoot());
        applySystemInsets();

        PhotoCrop savedCrop = readCrop(savedInstanceState);
        if (savedCrop != null) {
            binding.cropView.setCrop(savedCrop);
        }
        binding.backButton.setOnClickListener(view -> finish());
        binding.rotateButton.setOnClickListener(view ->
                binding.cropView.setCrop(binding.cropView.getCrop().rotateClockwise()));
        binding.resetButton.setOnClickListener(view -> binding.cropView.setCrop(PhotoCrop.FULL_IMAGE));
        binding.applyButton.setOnClickListener(view -> {
            Bundle result = new Bundle();
            writeCrop(result, binding.cropView.getCrop());
            setResult(RESULT_OK, new Intent().putExtras(result));
            finish();
        });

        long documentId = getIntent().getLongExtra(DOCUMENT_ID, -1L);
        if (documentId <= 0L) {
            showLoadError();
            return;
        }
        new AnalysisRepository(this).loadDocument(documentId, new AnalysisRepository.Callback<>() {
            @Override
            public void onSuccess(AnalysisDocumentEntity document) {
                runOnUiThread(() -> loadPreview(document));
            }

            @Override
            public void onError(Exception error) {
                runOnUiThread(PhotoCropActivity.this::showLoadError);
            }
        });
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        writeCrop(outState, binding.cropView.getCrop());
    }

    @Override
    protected void onDestroy() {
        previewExecutor.shutdownNow();
        if (preview != null) {
            binding.cropView.setBitmap(null);
            preview.recycle();
            preview = null;
        }
        super.onDestroy();
    }

    private void loadPreview(AnalysisDocumentEntity document) {
        if (isFinishing() || isDestroyed()) {
            return;
        }
        if (document == null || !"IMAGE".equals(document.sourceType) || document.localPath == null) {
            showLoadError();
            return;
        }
        previewExecutor.execute(() -> {
            try {
                Bitmap decoded = PhotoBitmapLoader.decode(new File(document.localPath), PREVIEW_MAX_SIDE);
                runOnUiThread(() -> showPreview(decoded));
            } catch (IOException | RuntimeException error) {
                runOnUiThread(this::showLoadError);
            }
        });
    }

    private void showPreview(Bitmap bitmap) {
        if (isFinishing() || isDestroyed()) {
            bitmap.recycle();
            return;
        }
        preview = bitmap;
        binding.cropView.setBitmap(bitmap);
        binding.progressBar.setVisibility(View.GONE);
        binding.rotateButton.setEnabled(true);
        binding.resetButton.setEnabled(true);
        binding.applyButton.setEnabled(true);
    }

    private void showLoadError() {
        if (!isFinishing() && !isDestroyed()) {
            Toast.makeText(this, R.string.photo_crop_load_error, Toast.LENGTH_LONG).show();
            finish();
        }
    }

    private void applySystemInsets() {
        int padding = Math.round(16 * getResources().getDisplayMetrics().density);
        ViewCompat.setOnApplyWindowInsetsListener(binding.getRoot(), (view, insets) -> {
            Insets bars = insets.getInsets(WindowInsetsCompat.Type.systemBars()
                    | WindowInsetsCompat.Type.displayCutout());
            view.setPadding(padding + bars.left, padding + bars.top,
                    padding + bars.right, padding + bars.bottom);
            return insets;
        });
    }
}
