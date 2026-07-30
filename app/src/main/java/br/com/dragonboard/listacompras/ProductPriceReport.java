package br.com.dragonboard.listacompras;

import java.util.List;

public final class ProductPriceReport {
    public final long productId;
    public final String productName;
    public final String brand;
    public final String category;
    public final ReportPeriod period;
    public final int occurrenceCount;
    public final List<ProductPriceSeries> series;

    public ProductPriceReport(Product product, ReportPeriod period,
                              List<ProductPriceSeries> series) {
        productId = product.id;
        productName = product.name;
        brand = product.brand;
        category = product.category;
        this.period = period;
        this.series = series;
        int count = 0;
        for (ProductPriceSeries item : series) count += item.points.size();
        occurrenceCount = count;
    }
}
