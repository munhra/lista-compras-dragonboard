package br.com.dragonboard.listacompras;

public final class AssociationResult {
    public final long productId;
    public final String productName;
    public final int linkedItemCount;
    public final boolean createdProduct;

    public AssociationResult(long productId, String productName,
                             int linkedItemCount, boolean createdProduct) {
        this.productId = productId;
        this.productName = productName;
        this.linkedItemCount = linkedItemCount;
        this.createdProduct = createdProduct;
    }
}
