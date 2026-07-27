package br.com.dragonboard.listacompras;

import java.util.List;

public final class ProductCatalogPage {
    public final List<ProductCatalogItem> products;
    public final int limit;
    public final int offset;
    public final long totalCount;

    public ProductCatalogPage(List<ProductCatalogItem> products, int limit,
                              int offset, long totalCount) {
        this.products = products;
        this.limit = limit;
        this.offset = offset;
        this.totalCount = totalCount;
    }

    public boolean hasMore() {
        return offset + products.size() < totalCount;
    }
}
