package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.AssociationResult;
import br.com.dragonboard.listacompras.PendingAssociationPage;
import br.com.dragonboard.listacompras.PendingPurchaseItem;
import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.repository.PendingAssociationRepository;
import br.com.dragonboard.listacompras.repository.ProductRepository;

import java.util.List;

public final class PendingAssociationService {
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;

    private final PendingAssociationRepository pending;
    private final ProductRepository products;

    public PendingAssociationService(PendingAssociationRepository pending,
                                     ProductRepository products) {
        this.pending = pending;
        this.products = products;
    }

    public PendingAssociationPage getPage(int limit, int offset) {
        return getPage("", limit, offset);
    }

    public PendingAssociationPage getPage(String query, int limit, int offset) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Limite deve estar entre 1 e " + MAX_LIMIT);
        }
        if (offset < 0) throw new IllegalArgumentException("Offset inválido");
        String term = query == null ? "" : query.trim();
        return new PendingAssociationPage(pending.listPending(term, limit, offset),
                limit, offset, pending.countPending(term));
    }

    public List<Product> searchProducts(String query, int limit) {
        String term = query == null ? "" : query.trim();
        if (term.length() < 2) {
            throw new IllegalArgumentException("Digite pelo menos 2 caracteres");
        }
        int safeLimit = Math.max(1, Math.min(limit, 20));
        return products.search(term, safeLimit);
    }

    public List<Product> searchUnassignedProducts(String query, int limit) {
        String term = query == null ? "" : query.trim();
        if (term.length() < 2) {
            throw new IllegalArgumentException("Digite pelo menos 2 caracteres");
        }
        return products.searchUnassigned(term, Math.max(1, Math.min(limit, 20)));
    }

    public List<PendingPurchaseItem> searchPendingCandidates(String query, int limit) {
        String term = query == null ? "" : query.trim();
        if (term.length() < 2) {
            throw new IllegalArgumentException("Digite pelo menos 2 caracteres");
        }
        return pending.searchPending(term, Math.max(1, Math.min(limit, 20)));
    }

    public AssociationResult associate(long itemId, long productId) {
        return pending.associate(itemId, productId);
    }

    public AssociationResult createProductAndAssociate(long itemId, String name,
                                                       String brand, String category,
                                                       String unit) {
        return pending.createProductAndAssociate(itemId, name, brand, category, unit);
    }

    public AssociationResult createProductAndAssociateShoppingItem(
            long pendingItemId, long shoppingItemId, String name, String brand,
            String category, String unit) {
        return pending.createProductAndAssociateShoppingItem(
                pendingItemId, shoppingItemId, name, brand, category, unit);
    }
}
