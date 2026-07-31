package br.com.dragonboard.listacompras;

public final class ProductPurchaseSource {
    public final long merchantId;
    public final String merchantCnpj;
    public final String merchantName;
    public final String merchantCode;
    public final String receiptDescription;
    public final int occurrenceCount;

    public ProductPurchaseSource(long merchantId, String merchantCnpj,
                                 String merchantName,
                                 String merchantCode, String receiptDescription,
                                 int occurrenceCount) {
        this.merchantId = merchantId;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.merchantCode = merchantCode;
        this.receiptDescription = receiptDescription;
        this.occurrenceCount = occurrenceCount;
    }
}
