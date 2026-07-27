package br.com.dragonboard.listacompras.service;

import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ProductImageServiceTest {
    @Test public void calculatesPowerOfTwoSampleWithoutExceedingDecodeLimit() {
        assertEquals(1, ProductImageService.calculateInSampleSize(1200, 800, 1600));
        assertEquals(2, ProductImageService.calculateInSampleSize(3200, 1800, 1600));
        assertEquals(4, ProductImageService.calculateInSampleSize(6000, 4000, 1600));
    }

    @Test public void acceptsOnlyManagedProductImagePaths() {
        assertTrue(ProductImageService.isManagedImagePath(
                "product_images/manual-42.jpg"));
        assertFalse(ProductImageService.isManagedImagePath(
                "product_images/7891234567895.jpg"));
        assertFalse(ProductImageService.isManagedImagePath(
                "product_images/../manual-42.jpg"));
        assertFalse(ProductImageService.isManagedImagePath(null));
    }
}
