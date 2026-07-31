package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.ProductDeletionImpact;
import br.com.dragonboard.listacompras.ProductDetails;
import br.com.dragonboard.listacompras.ProductSourceReleaseResult;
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

    public ProductDeletionImpact getDeletionImpact(long productId) {
        requireProductId(productId);
        return repository.findDeletionImpact(productId);
    }

    public ProductDeletionImpact deleteProductAndReleaseItems(long productId) {
        requireProductId(productId);
        return repository.deleteProductAndReleaseItems(productId);
    }

    public ProductSourceReleaseResult releasePurchaseSource(
            long productId, long merchantId, String merchantCode) {
        requireProductId(productId);
        if (merchantId <= 0) {
            throw new IllegalArgumentException("Estabelecimento inválido");
        }
        return repository.releasePurchaseSource(productId, merchantId, merchantCode);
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
