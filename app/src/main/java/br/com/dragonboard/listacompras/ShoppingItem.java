package br.com.dragonboard.listacompras;

import java.util.Collections;
import java.util.List;

public final class ShoppingItem {
    public final long id;
    public final String internalCode;
    public final String name;
    public final long priceCents;
    public final String brand;
    public final String category;
    public final String unit;
    public final int displayOrder;
    public final boolean active;
    public final boolean printable;
    public final Long primaryProductId;
    public final Long averagePaidPriceCents;
    public final int historicalPriceCount;
    public final long referencePriceCents;
    public final Long manualPriceCents;
    public final String priceSource;
    public final List<Product> products;

    public ShoppingItem(long id, String internalCode, String name,
                        long referencePriceCents,
                        String brand, String category, String unit, int displayOrder,
                        boolean active, boolean printable, Long primaryProductId,
                        Long averagePaidPriceCents,
                        int historicalPriceCount, Long manualPriceCents,
                        List<Product> products) {
        this.id = id;
        this.internalCode = internalCode;
        this.name = name;
        this.priceCents = resolvePriceCents(
                manualPriceCents, averagePaidPriceCents, referencePriceCents);
        this.brand = brand;
        this.category = category;
        this.unit = unit;
        this.displayOrder = displayOrder;
        this.active = active;
        this.printable = printable;
        this.primaryProductId = primaryProductId;
        this.averagePaidPriceCents = averagePaidPriceCents;
        this.historicalPriceCount = historicalPriceCount;
        this.referencePriceCents = referencePriceCents;
        this.manualPriceCents = manualPriceCents;
        this.priceSource = manualPriceCents != null ? "manual" :
                (averagePaidPriceCents != null ? "historical" : "reference");
        this.products = Collections.unmodifiableList(products);
    }

    public static long resolvePriceCents(Long manualPriceCents,
                                         Long averagePaidPriceCents,
                                         long referencePriceCents) {
        if (manualPriceCents != null) return manualPriceCents;
        if (averagePaidPriceCents != null) return averagePaidPriceCents;
        return referencePriceCents;
    }
}
