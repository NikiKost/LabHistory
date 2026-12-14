package ru.labhistory.app.ocr;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;

import androidx.exifinterface.media.ExifInterface;

import java.io.File;
import java.io.IOException;

import ru.labhistory.app.domain.PhotoCrop;

public final class PhotoBitmapLoader {
    private PhotoBitmapLoader() {
    }

    // Takes ownership of the decoded bitmap.
    static Bitmap applyCrop(Bitmap bitmap, PhotoCrop crop) {
        PhotoCrop original = crop.inOriginalOrientation();
        int width = bitmap.getWidth();
        int height = bitmap.getHeight();
        int left = Math.min(width - 1, Math.round(original.left * width));
        int top = Math.min(height - 1, Math.round(original.top * height));
        int right = Math.max(left + 1, Math.round(original.right * width));
        int bottom = Math.max(top + 1, Math.round(original.bottom * height));
        Matrix rotation = new Matrix();
        rotation.setRotate(crop.quarterTurns * 90f);
        Bitmap output = Bitmap.createBitmap(
                bitmap, left, top, right - left, bottom - top, rotation, false);
        if (output != bitmap) {
            bitmap.recycle();
        }
        return output;
    }

    public static Bitmap decode(File source, int maxSide) throws IOException {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(source.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IOException("Не удалось прочитать изображение");
        }

        int sampleSize = 1;
        while (Math.max(bounds.outWidth, bounds.outHeight) / sampleSize > maxSide) {
            sampleSize *= 2;
        }

        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap decoded = BitmapFactory.decodeFile(source.getAbsolutePath(), options);
        if (decoded == null) {
            throw new IOException("Не удалось декодировать изображение");
        }
        return applyExifRotation(source, decoded);
    }

    private static Bitmap applyExifRotation(File source, Bitmap bitmap) {
        try {
            ExifInterface exif = new ExifInterface(source.getAbsolutePath());
            int orientation = exif.getAttributeInt(
                    ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL
            );
            float rotation;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) {
                rotation = 90f;
            } else if (orientation == ExifInterface.ORIENTATION_ROTATE_180) {
                rotation = 180f;
            } else if (orientation == ExifInterface.ORIENTATION_ROTATE_270) {
                rotation = 270f;
            } else {
                return bitmap;
            }

            Matrix matrix = new Matrix();
            matrix.postRotate(rotation);
            Bitmap rotated = Bitmap.createBitmap(
                    bitmap,
                    0,
                    0,
                    bitmap.getWidth(),
                    bitmap.getHeight(),
                    matrix,
                    true
            );
            if (rotated != bitmap) {
                bitmap.recycle();
            }
            return rotated;
        } catch (IOException ignored) {
            return bitmap;
        }
    }

}
