package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.ProductDetails;
import br.com.dragonboard.listacompras.repository.ProductRepository;

public final class ProductDetailsService {
    private final ProductRepository repository;

    public ProductDetailsService(ProductRepository repository) {
        this.repository = repository;
    }

    public ProductDetails getDetails(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        return repository.findDetails(productId);
    }

    public String getImagePath(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        return repository.findImagePath(productId);
    }

    public ProductDetails addGtin(long productId, String gtin) {
        requireProductId(productId);
        repository.associateGtin(productId, gtin);
        return repository.findDetails(productId);
    }

    public ProductDetails setPrimaryGtin(long productId, String gtin) {
        requireProductId(productId);
        repository.setPrimaryGtin(productId, gtin);
        return repository.findDetails(productId);
    }

    public ProductDetails removeGtin(long productId, String gtin) {
        requireProductId(productId);
        repository.removeGtin(productId, gtin);
        return repository.findDetails(productId);
    }

    private void requireProductId(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
    }

    public static boolean isSafeImagePath(String relativePath) {
        return relativePath != null && relativePath.startsWith("product_images/") &&
                relativePath.length() > "product_images/".length() &&
                !relativePath.contains("..") && relativePath.indexOf('\\') < 0;
    }
}
