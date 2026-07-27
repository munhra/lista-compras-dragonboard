package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PurchaseHistoryPageTest {
    @Test public void hasMoreWhenRowsRemainAfterCurrentPage() {
        PurchaseSummary summary = new PurchaseSummary(
                1, "123", "12345678000199", "Mercado", 1L, 100L,
                0, 1, null, 1, 0);
        PurchaseHistoryPage page = new PurchaseHistoryPage(
                Arrays.asList(summary, summary), 2, 2, 5);

        assertTrue(page.hasMore());
    }

    @Test public void hasNoMoreRowsWhenHistoryIsComplete() {
        PurchaseHistoryPage page = new PurchaseHistoryPage(
                Collections.<PurchaseSummary>emptyList(), 20, 3, 3);

        assertFalse(page.hasMore());
    }
}
