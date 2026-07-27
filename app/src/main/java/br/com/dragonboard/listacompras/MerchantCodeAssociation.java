package br.com.dragonboard.listacompras;

public final class MerchantCodeAssociation {
    public final long merchantId;
    public final String merchantCnpj;
    public final String merchantName;
    public final String merchantCode;
    public final long confirmedAt;

    public MerchantCodeAssociation(long merchantId, String merchantCnpj,
                                   String merchantName, String merchantCode,
                                   long confirmedAt) {
        this.merchantId = merchantId;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.merchantCode = merchantCode;
        this.confirmedAt = confirmedAt;
    }
}
