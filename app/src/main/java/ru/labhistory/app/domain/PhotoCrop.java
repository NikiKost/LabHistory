package ru.labhistory.app.domain;

/** Crop bounds in the displayed photo, normalized to its width and height after rotation. */
public final class PhotoCrop {
    public static final PhotoCrop FULL_IMAGE = new PhotoCrop(0, 0f, 0f, 1f, 1f);

    public final int quarterTurns;
    public final float left;
    public final float top;
    public final float right;
    public final float bottom;

    public PhotoCrop(int quarterTurns, float left, float top, float right, float bottom) {
        if (quarterTurns < 0 || quarterTurns > 3
                || !(left >= 0f && top >= 0f && right <= 1f && bottom <= 1f
                && left < right && top < bottom)) {
            throw new IllegalArgumentException("Некорректная рамка фотографии");
        }
        this.quarterTurns = quarterTurns;
        this.left = left;
        this.top = top;
        this.right = right;
        this.bottom = bottom;
    }

    public PhotoCrop rotateClockwise() {
        return new PhotoCrop((quarterTurns + 1) % 4, 1f - bottom, left, 1f - top, right);
    }

    public PhotoCrop inOriginalOrientation() {
        PhotoCrop crop = this;
        while (crop.quarterTurns != 0) {
            crop = crop.rotateClockwise();
        }
        return crop;
    }
}
