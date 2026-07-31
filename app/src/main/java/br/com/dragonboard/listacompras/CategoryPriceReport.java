package br.com.dragonboard.listacompras;

import java.util.List;

public final class CategoryPriceReport {
    public final long categoryId;
    public final String categoryName;
    public final String defaultUnit;
    public final int productCount;
    public final ReportPeriod period;
    public final int occurrenceCount;
    public final List<ProductPriceSeries> series;

    public CategoryPriceReport(ReportCategory category, ReportPeriod period,
                               List<ProductPriceSeries> series) {
        categoryId = category.id;
        categoryName = category.name;
        defaultUnit = category.unit;
        productCount = category.productCount;
        this.period = period;
        this.series = series;
        int count = 0;
        for (ProductPriceSeries item : series) count += item.points.size();
        occurrenceCount = count;
    }
}
