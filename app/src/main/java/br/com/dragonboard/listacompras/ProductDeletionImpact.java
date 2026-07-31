package br.com.dragonboard.listacompras;

public final class ProductDeletionImpact {
    public final long productId;
    public final String productName;
    public final Long sourcePurchaseItemId;
    public final int linkedPurchaseItemCount;
    public final int purchaseCount;
    public final int gtinCount;
    public final int localCodeCount;
    public final int merchantCodeCount;
    public final int categoryCount;
    public final String imagePath;

    public ProductDeletionImpact(long productId, String productName,
                                 Long sourcePurchaseItemId,
                                 int linkedPurchaseItemCount, int purchaseCount,
                                 int gtinCount, int localCodeCount,
                                 int merchantCodeCount, int categoryCount,
                                 String imagePath) {
        this.productId = productId;
        this.productName = productName;
        this.sourcePurchaseItemId = sourcePurchaseItemId;
        this.linkedPurchaseItemCount = linkedPurchaseItemCount;
        this.purchaseCount = purchaseCount;
        this.gtinCount = gtinCount;
        this.localCodeCount = localCodeCount;
        this.merchantCodeCount = merchantCodeCount;
        this.categoryCount = categoryCount;
        this.imagePath = imagePath;
    }

    public boolean hasTrackedCreationOrigin() {
        return sourcePurchaseItemId != null;
    }

    public boolean hasImage() {
        return imagePath != null && imagePath.trim().length() > 0;
    }
}
