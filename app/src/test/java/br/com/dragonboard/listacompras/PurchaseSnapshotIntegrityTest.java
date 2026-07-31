package br.com.dragonboard.listacompras;

import org.junit.Test;

public final class PurchaseSnapshotIntegrityTest {
    @Test public void acceptsReleaseThatPreservesEverySnapshot() {
        PurchaseSnapshotIntegrity.requireProductReleasePreserved(
                120, 120, 30, 34, 4);
    }

    @Test(expected = IllegalStateException.class)
    public void rejectsDeletionOfAnyReceiptSnapshot() {
        PurchaseSnapshotIntegrity.requireProductReleasePreserved(
                120, 119, 30, 34, 4);
    }

    @Test(expected = IllegalStateException.class)
    public void rejectsReleaseThatDoesNotNullEveryLinkedItem() {
        PurchaseSnapshotIntegrity.requireProductReleasePreserved(
                120, 120, 30, 33, 4);
    }
}
