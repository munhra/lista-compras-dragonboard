package br.com.dragonboard.listacompras;

import java.util.List;

public final class ProductPriceSeries {
    public final String unit;
    public final long firstPriceCents;
    public final long latestPriceCents;
    public final long minimumPriceCents;
    public final long maximumPriceCents;
    public final long changeCents;
    public final Double changePercent;
    public final List<ProductPricePoint> points;

    public ProductPriceSeries(String unit, List<ProductPricePoint> points) {
        if (points == null || points.isEmpty()) {
            throw new IllegalArgumentException("Série de preços vazia");
        }
        this.unit = unit;
        this.points = points;
        firstPriceCents = points.get(0).unitPriceCents;
        latestPriceCents = points.get(points.size() - 1).unitPriceCents;
        long minimum = firstPriceCents;
        long maximum = firstPriceCents;
        for (ProductPricePoint point : points) {
            minimum = Math.min(minimum, point.unitPriceCents);
            maximum = Math.max(maximum, point.unitPriceCents);
        }
        minimumPriceCents = minimum;
        maximumPriceCents = maximum;
        changeCents = latestPriceCents - firstPriceCents;
        changePercent = firstPriceCents == 0 ? null :
                (latestPriceCents - firstPriceCents) * 100.0 / firstPriceCents;
    }
}
