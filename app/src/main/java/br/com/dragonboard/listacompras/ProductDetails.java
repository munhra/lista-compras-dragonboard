package br.com.dragonboard.listacompras;

import java.util.List;

public final class ProductDetails {
    public final long id;
    public final String name;
    public final long plannedPriceCents;
    public final String brand;
    public final String category;
    public final Long categoryId;
    public final String unit;
    public final long createdAt;
    public final long updatedAt;
    public final String imagePath;
    public final String imageSource;
    public final String imageSourceUrl;
    public final String imageUpdatedAt;
    public final String primaryGtin;
    public final List<String> gtins;
    public final List<String> localCodes;
    public final List<MerchantCodeAssociation> merchantCodes;
    public final List<ProductPurchaseOccurrence> purchaseOccurrences;

    public ProductDetails(long id, String name, long plannedPriceCents,
                          String brand, String category, Long categoryId, String unit,
                          long createdAt, long updatedAt, String imagePath,
                          String imageSource, String imageSourceUrl,
                          String imageUpdatedAt, String primaryGtin, List<String> gtins,
                          List<String> localCodes,
                          List<MerchantCodeAssociation> merchantCodes,
                          List<ProductPurchaseOccurrence> purchaseOccurrences) {
        this.id = id;
        this.name = name;
        this.plannedPriceCents = plannedPriceCents;
        this.brand = brand;
        this.category = category;
        this.categoryId = categoryId;
        this.unit = unit;
        this.createdAt = createdAt;
        this.updatedAt = updatedAt;
        this.imagePath = imagePath;
        this.imageSource = imageSource;
        this.imageSourceUrl = imageSourceUrl;
        this.imageUpdatedAt = imageUpdatedAt;
        this.primaryGtin = primaryGtin;
        this.gtins = gtins;
        this.localCodes = localCodes;
        this.merchantCodes = merchantCodes;
        this.purchaseOccurrences = purchaseOccurrences;
    }
}
