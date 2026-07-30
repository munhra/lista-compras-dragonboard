package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public final class ProductPriceSeriesTest {
    @Test public void calculatesPriceRangeAndVariation() {
        ProductPriceSeries series = new ProductPriceSeries("un", Arrays.asList(
                point(1, 1000),
                point(2, 800),
                point(3, 1250)));

        assertEquals(1000, series.firstPriceCents);
        assertEquals(1250, series.latestPriceCents);
        assertEquals(800, series.minimumPriceCents);
        assertEquals(1250, series.maximumPriceCents);
        assertEquals(250, series.changeCents);
        assertEquals(25.0, series.changePercent, 0.001);
    }

    @Test public void omitsPercentageWhenFirstPriceIsZero() {
        ProductPriceSeries series = new ProductPriceSeries("kg", Arrays.asList(
                point(1, 0),
                point(2, 500)));

        assertNull(series.changePercent);
        assertEquals(500, series.changeCents);
    }

    private ProductPricePoint point(long id, long unitPriceCents) {
        return new ProductPricePoint(
                id, id, id * 1000, id * 1000, id * 1000,
                "12345678000199", "Mercado", "1", "un",
                unitPriceCents, 0, unitPriceCents);
    }
}
