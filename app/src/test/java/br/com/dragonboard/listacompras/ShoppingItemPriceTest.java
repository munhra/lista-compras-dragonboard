package br.com.dragonboard.listacompras;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public final class ShoppingItemPriceTest {
    @Test public void manualPriceHasPriority() {
        assertEquals(700, ShoppingItem.resolvePriceCents(700L, 600L, 500));
    }

    @Test public void historicalAverageReplacesInitialReference() {
        assertEquals(600, ShoppingItem.resolvePriceCents(null, 600L, 500));
    }

    @Test public void initialReferenceIsFallbackWithoutHistory() {
        assertEquals(500, ShoppingItem.resolvePriceCents(null, null, 500));
    }
}
