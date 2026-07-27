package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.DashboardSummary;
import br.com.dragonboard.listacompras.repository.ShoppingListRepository;

public final class DashboardService {
    private final ShoppingListRepository repository;

    public DashboardService(ShoppingListRepository repository) {
        this.repository = repository;
    }

    public DashboardSummary getOpenListSummary() {
        return repository.getDashboardSummary(12);
    }
}
