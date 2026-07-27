package br.com.dragonboard.listacompras;

import java.util.List;

public final class PurchaseHistoryPage {
    public final List<PurchaseSummary> purchases;
    public final int limit;
    public final int offset;
    public final long totalCount;

    public PurchaseHistoryPage(List<PurchaseSummary> purchases, int limit, int offset,
                               long totalCount) {
        this.purchases = purchases;
        this.limit = limit;
        this.offset = offset;
        this.totalCount = totalCount;
    }

    public boolean hasMore() {
        return offset + purchases.size() < totalCount;
    }
}
