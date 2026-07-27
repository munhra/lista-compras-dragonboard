package br.com.dragonboard.listacompras;

public final class Product {
    public final long id;
    public final String barcode;
    public final String name;
    public final long priceCents;
    public final String brand;
    public final String category;
    public final String unit;

    public Product(long id, String barcode, String name, long priceCents, String brand,
                   String category, String unit) {
        this.id = id;
        this.barcode = barcode;
        this.name = name;
        this.priceCents = priceCents;
        this.brand = brand;
        this.category = category;
        this.unit = unit;
    }

    public Product(String barcode, String name, long priceCents, String brand,
                   String category, String unit) {
        this(0, barcode, name, priceCents, brand, category, unit);
    }
}
