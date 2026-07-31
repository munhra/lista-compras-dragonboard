package br.com.dragonboard.listacompras;

import java.util.List;

public final class PendingAssociationPage {
    public final List<PendingPurchaseItem> items;
    public final int limit;
    public final int offset;
    public final long totalCount;
    public final String scope;

    public PendingAssociationPage(List<PendingPurchaseItem> items, int limit,
                                  int offset, long totalCount) {
        this(items, limit, offset, totalCount, "available");
    }

    public PendingAssociationPage(List<PendingPurchaseItem> items, int limit,
                                  int offset, long totalCount, String scope) {
        this.items = items;
        this.limit = limit;
        this.offset = offset;
        this.totalCount = totalCount;
        this.scope = scope;
    }

    public boolean hasMore() {
        return offset + items.size() < totalCount;
    }
}
