package br.com.dragonboard.listacompras.service;

import org.junit.Test;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ProductDetailsServiceTest {
    @Test public void acceptsOnlyFilesInsideProductImageDirectory() {
        assertTrue(ProductDetailsService.isSafeImagePath(
                "product_images/7891234567895.jpg"));
        assertFalse(ProductDetailsService.isSafeImagePath(
                "product_images/../shopping.db"));
        assertFalse(ProductDetailsService.isSafeImagePath(
                "product_images\\secret.jpg"));
        assertFalse(ProductDetailsService.isSafeImagePath("other/image.jpg"));
        assertFalse(ProductDetailsService.isSafeImagePath(null));
    }
}
