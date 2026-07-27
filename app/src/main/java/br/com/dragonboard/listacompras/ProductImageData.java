package br.com.dragonboard.listacompras;

public final class ProductImageData {
    public final long productId;
    public final String relativePath;
    public final String mimeType;
    public final byte[] data;
    public final int width;
    public final int height;

    public ProductImageData(long productId, String relativePath, String mimeType,
                            byte[] data, int width, int height) {
        this.productId = productId;
        this.relativePath = relativePath;
        this.mimeType = mimeType;
        this.data = data;
        this.width = width;
        this.height = height;
    }
}
