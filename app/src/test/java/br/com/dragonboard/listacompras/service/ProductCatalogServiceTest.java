package br.com.dragonboard.listacompras.service;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class ProductCatalogServiceTest {
    @Test public void acceptsSupportedCatalogFilters() {
        assertEquals("all", ProductCatalogService.normalizeFilter(null));
        assertEquals("missing-image",
                ProductCatalogService.normalizeFilter("missing-image"));
        assertEquals("incomplete",
                ProductCatalogService.normalizeFilter("incomplete"));
    }

    @Test(expected = IllegalArgumentException.class)
    public void rejectsUnknownCatalogFilter() {
        ProductCatalogService.normalizeFilter("unknown");
    }
}
