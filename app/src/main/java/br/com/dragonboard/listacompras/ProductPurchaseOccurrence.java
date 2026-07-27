package br.com.dragonboard.listacompras;

public final class ProductPurchaseOccurrence {
    public final long purchaseItemId;
    public final long purchaseId;
    public final Long issuedAt;
    public final long importedAt;
    public final String merchantCnpj;
    public final String merchantName;
    public final String receiptDescription;
    public final String quantity;
    public final String unit;
    public final long unitPriceCents;
    public final long discountCents;
    public final long totalCents;

    public ProductPurchaseOccurrence(long purchaseItemId, long purchaseId,
                                     Long issuedAt, long importedAt,
                                     String merchantCnpj, String merchantName,
                                     String receiptDescription, String quantity, String unit,
                                     long unitPriceCents, long discountCents, long totalCents) {
        this.purchaseItemId = purchaseItemId;
        this.purchaseId = purchaseId;
        this.issuedAt = issuedAt;
        this.importedAt = importedAt;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.receiptDescription = receiptDescription;
        this.quantity = quantity;
        this.unit = unit;
        this.unitPriceCents = unitPriceCents;
        this.discountCents = discountCents;
        this.totalCents = totalCents;
    }
}
