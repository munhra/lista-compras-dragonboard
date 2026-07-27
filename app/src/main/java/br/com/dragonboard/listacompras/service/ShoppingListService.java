package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.CartItem;
import br.com.dragonboard.listacompras.repository.ShoppingListRepository;

import java.util.List;

public final class ShoppingListService {
    private final ShoppingListRepository repository;

    public ShoppingListService(ShoppingListRepository repository) {
        this.repository = repository;
    }

    public boolean addBarcode(String barcode) {
        return barcode != null && barcode.trim().length() > 0 &&
                repository.addOrIncrement(barcode.trim());
    }

    public void clear() {
        repository.clearOpenList();
    }

    public void undoLastUnit() {
        repository.removeLastUnit();
    }

    public long finish() {
        return repository.finishOpenList();
    }

    public List<CartItem> getCurrentItems() {
        return repository.getOpenListItems();
    }
}
