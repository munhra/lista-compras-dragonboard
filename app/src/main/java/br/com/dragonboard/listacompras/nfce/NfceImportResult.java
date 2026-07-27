package br.com.dragonboard.listacompras.nfce;

public final class NfceImportResult {
    public final long purchaseId;
    public final boolean duplicate;
    public final String accessKey;
    public final String merchantName;
    public final int itemCount;
    public final int linkedItemCount;
    public final long totalCents;
    public final long discountCents;

    public NfceImportResult(long purchaseId, boolean duplicate, String accessKey,
                            String merchantName, int itemCount, int linkedItemCount,
                            long totalCents, long discountCents) {
        this.purchaseId = purchaseId;
        this.duplicate = duplicate;
        this.accessKey = accessKey;
        this.merchantName = merchantName;
        this.itemCount = itemCount;
        this.linkedItemCount = linkedItemCount;
        this.totalCents = totalCents;
        this.discountCents = discountCents;
    }
}
