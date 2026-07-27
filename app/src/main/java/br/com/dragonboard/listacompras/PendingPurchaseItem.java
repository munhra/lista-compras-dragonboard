package br.com.dragonboard.listacompras;

public final class PendingPurchaseItem {
    public final long id;
    public final long purchaseId;
    public final String accessKey;
    public final String merchantCnpj;
    public final String merchantName;
    public final Long issuedAt;
    public final long importedAt;
    public final String merchantCode;
    public final String reportedGtin;
    public final String receiptDescription;
    public final String quantity;
    public final String unit;
    public final long unitPriceCents;
    public final long discountCents;
    public final long totalCents;

    public PendingPurchaseItem(long id, long purchaseId, String accessKey,
                               String merchantCnpj, String merchantName,
                               Long issuedAt, long importedAt, String merchantCode,
                               String reportedGtin, String receiptDescription,
                               String quantity, String unit, long unitPriceCents,
                               long discountCents, long totalCents) {
        this.id = id;
        this.purchaseId = purchaseId;
        this.accessKey = accessKey;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.issuedAt = issuedAt;
        this.importedAt = importedAt;
        this.merchantCode = merchantCode;
        this.reportedGtin = reportedGtin;
        this.receiptDescription = receiptDescription;
        this.quantity = quantity;
        this.unit = unit;
        this.unitPriceCents = unitPriceCents;
        this.discountCents = discountCents;
        this.totalCents = totalCents;
    }
}
