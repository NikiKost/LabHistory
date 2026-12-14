package ru.labhistory.app.domain;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class PhotoCropTest {
    @Test
    public void clockwiseRotationKeepsTheSameRegionOfThePhoto() {
        PhotoCrop original = new PhotoCrop(0, 0.1f, 0.2f, 0.4f, 0.8f);
        PhotoCrop rotated = original.rotateClockwise();

        assertEquals(1, rotated.quarterTurns);
        assertEquals(0.2f, rotated.left, 0.0001f);
        assertEquals(0.1f, rotated.top, 0.0001f);
        assertEquals(0.8f, rotated.right, 0.0001f);
        assertEquals(0.4f, rotated.bottom, 0.0001f);
    }

    @Test
    public void cropMapsBackToOriginalCoordinatesAtEveryRotation() {
        PhotoCrop original = new PhotoCrop(0, 0.1f, 0.2f, 0.4f, 0.8f);
        PhotoCrop rotated = original;
        for (int turn = 0; turn < 4; turn++) {
            PhotoCrop decoded = rotated.inOriginalOrientation();
            assertEquals(0, decoded.quarterTurns);
            assertEquals(original.left, decoded.left, 0.0001f);
            assertEquals(original.top, decoded.top, 0.0001f);
            assertEquals(original.right, decoded.right, 0.0001f);
            assertEquals(original.bottom, decoded.bottom, 0.0001f);
            rotated = rotated.rotateClockwise();
        }
    }

    @Test(expected = IllegalArgumentException.class)
    public void zeroWidthCropIsRejected() {
        new PhotoCrop(0, 0.2f, 0.1f, 0.2f, 0.9f);
    }
}
