package br.com.dragonboard.listacompras;

public final class PurchaseSnapshotIntegrity {
    private PurchaseSnapshotIntegrity() {
    }

    public static void requireProductReleasePreserved(
            long snapshotCountBefore, long snapshotCountAfter,
            long unlinkedCountBefore, long unlinkedCountAfter,
            long expectedReleasedItems) {
        if (snapshotCountAfter != snapshotCountBefore ||
                unlinkedCountAfter - unlinkedCountBefore != expectedReleasedItems) {
            throw new IllegalStateException(
                    "Operação cancelada: os snapshots das NFC-e não foram preservados");
        }
    }
}
