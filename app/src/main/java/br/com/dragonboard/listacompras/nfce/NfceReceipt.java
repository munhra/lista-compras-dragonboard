package br.com.dragonboard.listacompras.nfce;

import java.util.Collections;
import java.util.List;

public final class NfceReceipt {
    public final String accessKey;
    public final String merchantCnpj;
    public final String merchantName;
    public final long issuedAt;
    public final long totalCents;
    public final long discountCents;
    public final List<Item> items;

    public NfceReceipt(String accessKey, String merchantCnpj, String merchantName,
                       long issuedAt, long totalCents, long discountCents, List<Item> items) {
        this.accessKey = accessKey;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.issuedAt = issuedAt;
        this.totalCents = totalCents;
        this.discountCents = discountCents;
        this.items = Collections.unmodifiableList(items);
    }

    public static final class Item {
        public final String merchantCode;
        public final String reportedGtin;
        public final String description;
        public final String quantity;
        public final String unit;
        public final long unitPriceCents;
        public final long totalCents;

        public Item(String merchantCode, String description, String quantity, String unit,
                    long unitPriceCents, long totalCents) {
            this(merchantCode, null, description, quantity, unit, unitPriceCents, totalCents);
        }

        public Item(String merchantCode, String reportedGtin, String description,
                    String quantity, String unit, long unitPriceCents, long totalCents) {
            this.merchantCode = merchantCode;
            this.reportedGtin = reportedGtin;
            this.description = description;
            this.quantity = quantity;
            this.unit = unit;
            this.unitPriceCents = unitPriceCents;
            this.totalCents = totalCents;
        }
    }
}
