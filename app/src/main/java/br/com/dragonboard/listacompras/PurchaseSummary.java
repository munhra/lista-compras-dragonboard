package br.com.dragonboard.listacompras;

public final class PurchaseSummary {
    public final long id;
    public final String accessKey;
    public final String merchantCnpj;
    public final String merchantName;
    public final Long issuedAt;
    public final Long totalCents;
    public final long discountCents;
    public final long createdAt;
    public final Long archivedAt;
    public final int itemCount;
    public final int unlinkedItemCount;

    public PurchaseSummary(long id, String accessKey, String merchantCnpj,
                           String merchantName, Long issuedAt, Long totalCents,
                           long discountCents, long createdAt, Long archivedAt, int itemCount,
                           int unlinkedItemCount) {
        this.id = id;
        this.accessKey = accessKey;
        this.merchantCnpj = merchantCnpj;
        this.merchantName = merchantName;
        this.issuedAt = issuedAt;
        this.totalCents = totalCents;
        this.discountCents = discountCents;
        this.createdAt = createdAt;
        this.archivedAt = archivedAt;
        this.itemCount = itemCount;
        this.unlinkedItemCount = unlinkedItemCount;
    }

    public boolean isArchived() {
        return archivedAt != null;
    }
}
