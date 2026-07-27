package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.PurchaseHistoryPage;
import br.com.dragonboard.listacompras.PurchaseDetails;
import br.com.dragonboard.listacompras.repository.PurchaseRepository;

public final class PurchaseHistoryService {
    public static final int DEFAULT_LIMIT = 20;
    public static final int MAX_LIMIT = 50;

    private final PurchaseRepository repository;

    public PurchaseHistoryService(PurchaseRepository repository) {
        this.repository = repository;
    }

    public PurchaseHistoryPage getPage(int limit, int offset) {
        return getPage(false, limit, offset);
    }

    public PurchaseHistoryPage getPage(boolean archived, int limit, int offset) {
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new IllegalArgumentException("Limite deve estar entre 1 e " + MAX_LIMIT);
        }
        if (offset < 0) throw new IllegalArgumentException("Offset inválido");
        return new PurchaseHistoryPage(repository.listSummaries(archived, limit, offset),
                limit, offset, repository.countPurchases(archived));
    }

    public PurchaseDetails getDetails(long purchaseId) {
        if (purchaseId <= 0) throw new IllegalArgumentException("Compra inválida");
        return repository.findDetails(purchaseId);
    }

    public PurchaseDetails archive(long purchaseId) {
        if (purchaseId <= 0) throw new IllegalArgumentException("Compra inválida");
        return repository.setArchived(purchaseId, true);
    }

    public PurchaseDetails restore(long purchaseId) {
        if (purchaseId <= 0) throw new IllegalArgumentException("Compra inválida");
        return repository.setArchived(purchaseId, false);
    }
}
