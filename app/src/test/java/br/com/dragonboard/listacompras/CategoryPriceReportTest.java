package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertEquals;

public final class CategoryPriceReportTest {
    @Test public void countsOccurrencesAcrossAssociatedProducts() {
        ProductPricePoint first = point(1, 10, "Produto A", 500);
        ProductPricePoint second = point(2, 11, "Produto B", 600);
        CategoryPriceReport report = new CategoryPriceReport(
                new ReportCategory(7, "Categoria", "UN", 2),
                new ReportPeriod(0, 10, "2026-01-01", "2026-02-01", "UTC"),
                Collections.singletonList(
                        new ProductPriceSeries("UN", Arrays.asList(first, second))));

        assertEquals(7, report.categoryId);
        assertEquals(2, report.productCount);
        assertEquals(2, report.occurrenceCount);
        assertEquals("Produto A", report.series.get(0).points.get(0).productName);
        assertEquals("Produto B", report.series.get(0).points.get(1).productName);
    }

    private ProductPricePoint point(long itemId, long productId, String productName,
                                    long priceCents) {
        return new ProductPricePoint(itemId, 1, productId, productName,
                itemId, null, itemId, "12345678000199", "Mercado", "1", "UN",
                priceCents, 0, priceCents);
    }
}
