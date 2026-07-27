package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public final class PendingAssociationPageTest {
    @Test public void reportsMoreRowsWhenPendingQueueContinues() {
        PendingPurchaseItem item = new PendingPurchaseItem(
                1, 1, "key", "12345678000199", "Mercado",
                1L, 1, "123", null, "ITEM", "1", "UN",
                100, 0, 100);
        PendingAssociationPage page = new PendingAssociationPage(
                Collections.singletonList(item), 1, 0, 2);

        assertTrue(page.hasMore());
    }

    @Test public void reportsCompleteEmptyQueue() {
        PendingAssociationPage page = new PendingAssociationPage(
                Collections.<PendingPurchaseItem>emptyList(), 20, 0, 0);

        assertFalse(page.hasMore());
    }
}
