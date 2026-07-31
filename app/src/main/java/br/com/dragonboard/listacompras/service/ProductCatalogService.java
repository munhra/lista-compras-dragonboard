package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ProductCatalogPage;
import br.com.dragonboard.listacompras.repository.ProductRepository;

public final class ProductCatalogService {
    public static final int DEFAULT_LIMIT = 24;
    public static final int MAX_LIMIT = 50;
    public static final String FILTER_ALL = "all";
    public static final String FILTER_MISSING_IMAGE = "missing-image";
    public static final String FILTER_INCOMPLETE = "incomplete";

    private final ProductRepository repository;

    public ProductCatalogService(ProductRepository repository) {
        this.repository = repository;
    }

    public ProductCatalogPage getPage(String query, String filter, int limit, int offset) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Limite deve estar entre 1 e " + MAX_LIMIT);
        }
        if (offset < 0) throw new IllegalArgumentException("Offset inválido");
        String safeFilter = normalizeFilter(filter);
        String safeQuery = query == null ? "" : query.trim();
        return new ProductCatalogPage(
                repository.listCatalog(safeQuery, safeFilter, limit, offset),
                limit, offset, repository.countCatalog(safeQuery, safeFilter));
    }

    public Product create(String name, String brand, Long categoryId, String unit,
                          long plannedPriceCents, String gtin) {
        long productId = repository.createCanonicalProduct(
                name, brand, categoryId, unit, plannedPriceCents, gtin);
        return repository.findById(productId);
    }

    public Product update(long productId, String name, String brand, Long categoryId,
                          String unit, long plannedPriceCents) {
        if (!repository.updateCatalogDetails(productId, name, brand, categoryId,
                unit, plannedPriceCents)) {
            throw new IllegalArgumentException("Produto não encontrado");
        }
        return repository.findById(productId);
    }

    public Product updateUnit(long productId, String unit) {
        if (!repository.updateUnit(productId, unit)) {
            throw new IllegalArgumentException("Produto n\u00e3o encontrado");
        }
        return repository.findById(productId);
    }

    public static String normalizeFilter(String filter) {
        String value = filter == null || filter.trim().length() == 0 ?
                FILTER_ALL : filter.trim();
        if (FILTER_ALL.equals(value) || FILTER_MISSING_IMAGE.equals(value) ||
                FILTER_INCOMPLETE.equals(value)) {
            return value;
        }
        throw new IllegalArgumentException("Filtro de catálogo inválido");
    }
}
