package br.com.dragonboard.listacompras;

public final class ProductCatalogItem {
    public final long id;
    public final String name;
    public final long plannedPriceCents;
    public final String brand;
    public final String category;
    public final Long categoryId;
    public final String unit;
    public final boolean hasImage;
    public final String primaryGtin;
    public final int gtinCount;
    public final int merchantCodeCount;
    public final int purchaseOccurrenceCount;
    public final boolean incomplete;

    public ProductCatalogItem(long id, String name, long plannedPriceCents,
                              String brand, String category, Long categoryId, String unit,
                              boolean hasImage, String primaryGtin, int gtinCount,
                              int merchantCodeCount, int purchaseOccurrenceCount,
                              boolean incomplete) {
        this.id = id;
        this.name = name;
        this.plannedPriceCents = plannedPriceCents;
        this.brand = brand;
        this.category = category;
        this.categoryId = categoryId;
        this.unit = unit;
        this.hasImage = hasImage;
        this.primaryGtin = primaryGtin;
        this.gtinCount = gtinCount;
        this.merchantCodeCount = merchantCodeCount;
        this.purchaseOccurrenceCount = purchaseOccurrenceCount;
        this.incomplete = incomplete;
    }
}
