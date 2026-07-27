package br.com.dragonboard.listacompras;

import java.util.List;

public final class PurchaseDetails {
    public final long id;
    public final String accessKey;
    public final String merchantCnpj;
    public final String merchantName;
    public final Long issuedAt;
    public final Long totalCents;
    public final long discountCents;
    public final long createdAt;
    public final Long archivedAt;
    public final List<PurchaseItemSnapshot> items;

    public PurchaseDetails(long id, String accessKey, String merchantCnpj,
                           String merchantName, Long issuedAt, Long totalCents,
                           long discountCents, long createdAt, Long archivedAt,
                           List<PurchaseItemSnapshot> items) {
        this.id = id;
        this.accessKey = accessKey;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.issuedAt = issuedAt;
        this.totalCents = totalCents;
        this.discountCents = discountCents;
        this.createdAt = createdAt;
        this.archivedAt = archivedAt;
        this.items = items;
    }

    public boolean isArchived() {
        return archivedAt != null;
    }

    public int unlinkedItemCount() {
        int count = 0;
        for (PurchaseItemSnapshot item : items) {
            if (item.productId == null) count++;
        }
        return count;
    }
}
