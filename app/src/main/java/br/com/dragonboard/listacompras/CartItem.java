package br.com.dragonboard.listacompras;

public final class CartItem {
    public final String barcode;
    public final String name;
    public final int quantity;
    public final long priceCents;
    public final Long productId;
    public final String imagePath;
    public final long lastAddedAt;

    public CartItem(String barcode, String name, int quantity, long priceCents,
                    Long productId, String imagePath, long lastAddedAt) {
        this.barcode = barcode;
        this.name = name;
        this.quantity = quantity;
        this.priceCents = priceCents;
        this.productId = productId;
        this.imagePath = imagePath;
        this.lastAddedAt = lastAddedAt;
    }
}
