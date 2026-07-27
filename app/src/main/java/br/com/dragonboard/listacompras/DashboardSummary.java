package br.com.dragonboard.listacompras;

import java.util.List;

public final class DashboardSummary {
    public final long listId;
    public final long openedAt;
    public final String storeName;
    public final int itemCount;
    public final long totalCents;
    public final List<CartItem> recentItems;

    public DashboardSummary(long listId, long openedAt, String storeName, int itemCount,
                            long totalCents, List<CartItem> recentItems) {
        this.listId = listId;
        this.openedAt = openedAt;
        this.storeName = storeName;
        this.itemCount = itemCount;
        this.totalCents = totalCents;
        this.recentItems = recentItems;
    }
}
