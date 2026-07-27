package br.com.dragonboard.listacompras;

public final class PurchaseItem {
    public final Long productId;
    public final String merchantCode;
    public final String reportedGtin;
    public final String receiptDescription;
    public final String quantity;
    public final String unit;
    public final long unitPriceCents;
    public final long discountCents;
    public final long totalCents;

    public PurchaseItem(Long productId, String merchantCode, String reportedGtin,
                        String receiptDescription, String quantity, String unit,
                        long unitPriceCents, long discountCents, long totalCents) {
        this.productId = productId;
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
