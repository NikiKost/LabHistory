package ru.labhistory.app.ui;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.RectF;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import ru.labhistory.app.R;
import ru.labhistory.app.domain.PhotoCrop;

public final class PhotoCropView extends View {
    private final Paint bitmapPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Paint overlayPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
    private final RectF imageBounds = new RectF();
    private final RectF bitmapBounds = new RectF();
    private final RectF selectionBounds = new RectF();
    private Bitmap bitmap;
    private PhotoCrop crop = PhotoCrop.FULL_IMAGE;
    private PhotoCrop startCrop;
    private float startX;
    private float startY;
    private int horizontalEdge;
    private int verticalEdge;

    public PhotoCropView(Context context, AttributeSet attrs) {
        super(context, attrs);
    }

    void setBitmap(Bitmap bitmap) {
        this.bitmap = bitmap;
        invalidate();
    }

    PhotoCrop getCrop() {
        return crop;
    }

    void setCrop(PhotoCrop crop) {
        this.crop = crop;
        startCrop = null;
        invalidate();
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);
        if (bitmap == null) {
            imageBounds.setEmpty();
            return;
        }
        boolean sideways = crop.quarterTurns % 2 != 0;
        int width = sideways ? bitmap.getHeight() : bitmap.getWidth();
        int height = sideways ? bitmap.getWidth() : bitmap.getHeight();
        float margin = dp(12);
        float scale = Math.min((getWidth() - 2 * margin) / width,
                (getHeight() - 2 * margin) / height);
        if (scale <= 0) {
            imageBounds.setEmpty();
            return;
        }
        float centerX = getWidth() / 2f;
        float centerY = getHeight() / 2f;
        float halfWidth = width * scale / 2f;
        float halfHeight = height * scale / 2f;
        imageBounds.set(centerX - halfWidth, centerY - halfHeight,
                centerX + halfWidth, centerY + halfHeight);
        float bitmapHalfWidth = bitmap.getWidth() * scale / 2f;
        float bitmapHalfHeight = bitmap.getHeight() * scale / 2f;
        bitmapBounds.set(-bitmapHalfWidth, -bitmapHalfHeight, bitmapHalfWidth, bitmapHalfHeight);
        canvas.save();
        canvas.translate(centerX, centerY);
        canvas.rotate(crop.quarterTurns * 90f);
        canvas.drawBitmap(bitmap, null, bitmapBounds, bitmapPaint);
        canvas.restore();

        projectSelection();
        overlayPaint.setStyle(Paint.Style.FILL);
        overlayPaint.setColor(0x99000000);
        canvas.drawRect(imageBounds.left, imageBounds.top, imageBounds.right, selectionBounds.top, overlayPaint);
        canvas.drawRect(imageBounds.left, selectionBounds.bottom, imageBounds.right, imageBounds.bottom, overlayPaint);
        canvas.drawRect(imageBounds.left, selectionBounds.top, selectionBounds.left, selectionBounds.bottom, overlayPaint);
        canvas.drawRect(selectionBounds.right, selectionBounds.top, imageBounds.right, selectionBounds.bottom, overlayPaint);
        overlayPaint.setStyle(Paint.Style.STROKE);
        overlayPaint.setStrokeWidth(dp(2));
        overlayPaint.setColor(Color.WHITE);
        canvas.drawRect(selectionBounds, overlayPaint);
        overlayPaint.setStyle(Paint.Style.FILL);
        drawHandle(canvas, selectionBounds.left, selectionBounds.top);
        drawHandle(canvas, selectionBounds.right, selectionBounds.top);
        drawHandle(canvas, selectionBounds.left, selectionBounds.bottom);
        drawHandle(canvas, selectionBounds.right, selectionBounds.bottom);
    }

    private void projectSelection() {
        selectionBounds.set(
                imageBounds.left + imageBounds.width() * crop.left,
                imageBounds.top + imageBounds.height() * crop.top,
                imageBounds.left + imageBounds.width() * crop.right,
                imageBounds.top + imageBounds.height() * crop.bottom
        );
    }

    private void drawHandle(Canvas canvas, float x, float y) {
        overlayPaint.setColor(Color.WHITE);
        canvas.drawCircle(x, y, dp(7), overlayPaint);
        overlayPaint.setColor(getContext().getColor(R.color.accent));
        canvas.drawCircle(x, y, dp(5), overlayPaint);
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        if (imageBounds.isEmpty()) {
            return false;
        }
        switch (event.getActionMasked()) {
            case MotionEvent.ACTION_DOWN:
                return startDrag(event.getX(), event.getY());
            case MotionEvent.ACTION_MOVE:
                if (startCrop != null && event.getPointerCount() == 1) {
                    moveFrame(event.getX(), event.getY());
                }
                return startCrop != null;
            case MotionEvent.ACTION_UP:
                if (startCrop == null) {
                    return false;
                }
                startCrop = null;
                performClick();
                return true;
            case MotionEvent.ACTION_CANCEL:
            case MotionEvent.ACTION_POINTER_DOWN:
                startCrop = null;
                return true;
            default:
                return true;
        }
    }

    @Override
    public boolean performClick() {
        return super.performClick();
    }

    private boolean startDrag(float x, float y) {
        projectSelection();
        float target = dp(24);
        if (x < selectionBounds.left - target || x > selectionBounds.right + target
                || y < selectionBounds.top - target || y > selectionBounds.bottom + target) {
            return false;
        }
        horizontalEdge = nearestEdge(x, selectionBounds.left, selectionBounds.right, target);
        verticalEdge = nearestEdge(y, selectionBounds.top, selectionBounds.bottom, target);
        startCrop = crop;
        startX = x;
        startY = y;
        return true;
    }

    private void moveFrame(float x, float y) {
        float dx = (x - startX) / imageBounds.width();
        float dy = (y - startY) / imageBounds.height();
        float left = startCrop.left;
        float top = startCrop.top;
        float right = startCrop.right;
        float bottom = startCrop.bottom;
        if (horizontalEdge == 0 && verticalEdge == 0) {
            dx = clamp(dx, -left, 1f - right);
            dy = clamp(dy, -top, 1f - bottom);
            left += dx;
            right += dx;
            top += dy;
            bottom += dy;
        } else {
            float minWidth = Math.min(right - left, Math.min(0.33f, dp(32) / imageBounds.width()));
            float minHeight = Math.min(bottom - top, Math.min(0.33f, dp(32) / imageBounds.height()));
            if (horizontalEdge < 0) {
                left = clamp(left + dx, 0f, right - minWidth);
            } else if (horizontalEdge > 0) {
                right = clamp(right + dx, left + minWidth, 1f);
            }
            if (verticalEdge < 0) {
                top = clamp(top + dy, 0f, bottom - minHeight);
            } else if (verticalEdge > 0) {
                bottom = clamp(bottom + dy, top + minHeight, 1f);
            }
        }
        crop = new PhotoCrop(startCrop.quarterTurns,
                clamp(left, 0f, 1f), clamp(top, 0f, 1f), clamp(right, 0f, 1f), clamp(bottom, 0f, 1f));
        invalidate();
    }

    private static int nearestEdge(float point, float start, float end, float target) {
        float fromStart = Math.abs(point - start);
        float fromEnd = Math.abs(point - end);
        return Math.min(fromStart, fromEnd) > target ? 0 : (fromStart <= fromEnd ? -1 : 1);
    }

    private static float clamp(float value, float min, float max) {
        return Math.max(min, Math.min(max, value));
    }

    private float dp(int size) {
        return size * getResources().getDisplayMetrics().density;
    }
}
