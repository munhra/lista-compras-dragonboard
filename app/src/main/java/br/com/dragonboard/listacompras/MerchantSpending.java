package br.com.dragonboard.listacompras;

public final class MerchantSpending {
    public final long merchantId;
    public final String merchantCnpj;
    public final String merchantName;
    public final long totalCents;
    public final int purchaseCount;

    public MerchantSpending(long merchantId, String merchantCnpj, String merchantName,
                            long totalCents, int purchaseCount) {
        this.merchantId = merchantId;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.totalCents = totalCents;
        this.purchaseCount = purchaseCount;
    }
}
