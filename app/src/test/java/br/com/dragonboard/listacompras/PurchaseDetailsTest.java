package br.com.dragonboard.listacompras;

import org.junit.Test;

import java.util.Arrays;

import static org.junit.Assert.assertEquals;

public final class PurchaseDetailsTest {
    @Test public void countsOnlyItemsWithoutCanonicalProduct() {
        PurchaseItemSnapshot linked = new PurchaseItemSnapshot(
                1, 10L, "Produto", "1", "7891234567895",
                "PRODUTO", "1", "UN", 100, 0, 100);
        PurchaseItemSnapshot pending = new PurchaseItemSnapshot(
                2, null, null, "2", null,
                "ITEM DESCONHECIDO", "1", "UN", 200, 0, 200);
        PurchaseDetails details = new PurchaseDetails(
                1, "key", "12345678000199", "Mercado", 1L,
                300L, 0, 1, null, Arrays.asList(linked, pending));

        assertEquals(1, details.unlinkedItemCount());
    }

    @Test public void reportsArchivedStateWithoutDroppingReceiptItems() {
        PurchaseItemSnapshot item = new PurchaseItemSnapshot(
                1, null, null, "2", null,
                "ITEM PRESERVADO", "1", "UN", 200, 0, 200);
        PurchaseDetails details = new PurchaseDetails(
                1, "key", "12345678000199", "Mercado", 1L,
                200L, 0, 1, 50L, Arrays.asList(item));

        assertEquals(true, details.isArchived());
        assertEquals(1, details.items.size());
    }
}
