package br.com.dragonboard.listacompras;

import java.util.Collections;
import java.util.List;

public final class Product {
    public final long id;
    public final String barcode;
    public final String name;
    public final long priceCents;
    public final String brand;
    public final String category;
    public final String unit;
    public final List<ProductPurchaseSource> purchaseSources;

    public Product(long id, String barcode, String name, long priceCents, String brand,
                   String category, String unit) {
        this(id, barcode, name, priceCents, brand, category, unit,
                Collections.<ProductPurchaseSource>emptyList());
    }

    public Product(long id, String barcode, String name, long priceCents, String brand,
                   String category, String unit,
                   List<ProductPurchaseSource> purchaseSources) {
        this.id = id;
        this.barcode = barcode;
        this.name = name;
        this.priceCents = priceCents;
        this.brand = brand;
        this.category = category;
        this.unit = unit;
        this.purchaseSources = Collections.unmodifiableList(purchaseSources);
    }

    public Product(String barcode, String name, long priceCents, String brand,
                   String category, String unit) {
        this(0, barcode, name, priceCents, brand, category, unit);
    }
}
