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
    public final Long primaryProductId;
    public final Long averagePaidPriceCents;
    public final int historicalPriceCount;
    public final List<Product> products;

    public ShoppingItem(long id, String internalCode, String name, long priceCents,
                        String brand, String category, String unit, int displayOrder,
                        boolean active, Long primaryProductId, Long averagePaidPriceCents,
                        int historicalPriceCount, List<Product> products) {
        this.id = id;
        this.internalCode = internalCode;
        this.name = name;
        this.priceCents = priceCents;
        this.brand = brand;
        this.category = category;
        this.unit = unit;
        this.displayOrder = displayOrder;
        this.active = active;
        this.primaryProductId = primaryProductId;
        this.averagePaidPriceCents = averagePaidPriceCents;
        this.historicalPriceCount = historicalPriceCount;
        this.products = Collections.unmodifiableList(products);
    }
}
