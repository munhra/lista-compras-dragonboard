package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.ShoppingItem;
import br.com.dragonboard.listacompras.ShoppingItemCode;
import br.com.dragonboard.listacompras.repository.ShoppingItemRepository;

import java.util.List;

public final class ShoppingItemService {
    private final ShoppingItemRepository repository;

    public ShoppingItemService(ShoppingItemRepository repository) {
        this.repository = repository;
    }

    public List<ShoppingItem> listAll() {
        return repository.listAll();
    }

    public ShoppingItem get(long itemId) {
        return requiredItem(itemId);
    }

    public ShoppingItem create(String name, String brand, String category, String unit,
                               long priceCents) {
        if (repository.countActive() >= ShoppingItemCode.MAX_PRINTED_ITEMS) {
            throw new IllegalArgumentException(
                    "O catálogo impresso já possui o limite de 50 itens");
        }
        int position = firstAvailablePosition();
        long id = repository.create(ShoppingItemCode.forPosition(position), name, brand,
                category, unit, priceCents, position);
        return repository.findById(id);
    }

    public ShoppingItem update(long itemId, String name, String brand, String category,
                               String unit, long priceCents) {
        if (!repository.update(itemId, name, brand, category, unit, priceCents)) {
            throw new IllegalArgumentException("Item planejado não encontrado");
        }
        return repository.findById(itemId);
    }

    public ShoppingItem associate(long itemId, long productId) {
        repository.associateProduct(itemId, productId);
        return requiredItem(itemId);
    }

    public ShoppingItem removeAssociation(long itemId, long productId) {
        if (!repository.removeProduct(itemId, productId)) {
            throw new IllegalArgumentException("Associação não encontrada");
        }
        return requiredItem(itemId);
    }

    public ShoppingItem setPrimaryProduct(long itemId, long productId) {
        if (!repository.setPrimaryProduct(itemId, productId)) {
            throw new IllegalArgumentException(
                    "O produto não está associado a este item impresso");
        }
        return requiredItem(itemId);
    }

    private ShoppingItem requiredItem(long itemId) {
        ShoppingItem item = repository.findById(itemId);
        if (item == null) throw new IllegalArgumentException("Item planejado não encontrado");
        return item;
    }

    private int firstAvailablePosition() {
        for (int position = 1; position <= ShoppingItemCode.MAX_PRINTED_ITEMS; position++) {
            if (!repository.codeExists(ShoppingItemCode.forPosition(position))) return position;
        }
        throw new IllegalArgumentException("Não há código interno disponível");
    }
}
