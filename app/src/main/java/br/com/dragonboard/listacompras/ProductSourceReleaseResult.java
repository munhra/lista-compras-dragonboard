package br.com.dragonboard.listacompras;

public final class ProductSourceReleaseResult {
    public final long productId;
    public final long merchantId;
    public final String merchantCode;
    public final int releasedItemCount;
    public final int preservedPurchaseCount;

    public ProductSourceReleaseResult(long productId, long merchantId,
                                      String merchantCode, int releasedItemCount,
                                      int preservedPurchaseCount) {
        this.productId = productId;
        this.merchantId = merchantId;
        this.merchantCode = merchantCode;
        this.releasedItemCount = releasedItemCount;
        this.preservedPurchaseCount = preservedPurchaseCount;
    }
}
