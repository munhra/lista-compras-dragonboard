package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertEquals;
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

    @Test public void preservesLinkedProductAndCategoryMetadata() {
        PendingPurchaseItem item = new PendingPurchaseItem(
                1, 1, "key", "12345678000199", "Mercado",
                1L, 1, "123", null, "ITEM", "1", "UN",
                100, 0, 100, 42L, "Produto", 7L, "Categoria");
        PendingAssociationPage page = new PendingAssociationPage(
                Collections.singletonList(item), 20, 0, 1, "all");

        assertEquals("all", page.scope);
        assertEquals(Long.valueOf(42), page.items.get(0).productId);
        assertEquals("Produto", page.items.get(0).productName);
        assertEquals(Long.valueOf(7), page.items.get(0).categoryId);
        assertEquals("Categoria", page.items.get(0).categoryName);
    }
}
