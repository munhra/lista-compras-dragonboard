package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class ProductCatalogPageTest {
    @Test public void reportsAdditionalCatalogRows() {
        ProductCatalogItem product = new ProductCatalogItem(
                1, "Produto", 0, null, null, null, "un",
                false, null, 0, 0, 0, true);
        ProductCatalogPage page = new ProductCatalogPage(
                Collections.singletonList(product), 1, 0, 2);

        assertTrue(page.hasMore());
    }

    @Test public void reportsCatalogPageAsComplete() {
        ProductCatalogPage page = new ProductCatalogPage(
                Collections.<ProductCatalogItem>emptyList(), 24, 0, 0);

        assertFalse(page.hasMore());
    }
}
