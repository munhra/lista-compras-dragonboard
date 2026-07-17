package br.com.dragonboard.listacompras;

final class CartItem {
    final String barcode;
    final String name;
    final int quantity;
    final long priceCents;

    CartItem(String barcode, String name, int quantity, long priceCents) {
        this.barcode = barcode;
        this.name = name;
        this.quantity = quantity;
        this.priceCents = priceCents;
    }
}
