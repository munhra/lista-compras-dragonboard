package br.com.dragonboard.listacompras.service;

import br.com.dragonboard.listacompras.ShoppingItem;
import br.com.dragonboard.listacompras.ShoppingItemCode;
import br.com.dragonboard.listacompras.repository.ShoppingItemRepository;

import java.util.List;

/**
 * Serviço de categorias da lista. Os nomes legados ShoppingItem permanecem
 * internamente para que a migração do banco e os backups anteriores sejam seguros.
 */
public final class ShoppingItemService {
    private final ShoppingItemRepository repository;

    public ShoppingItemService(ShoppingItemRepository repository) {
        this.repository = repository;
    }

    public List<ShoppingItem> listAll() {
        return repository.listAll();
    }

    public List<ShoppingItem> search(String query, int limit) {
        return repository.search(query, limit);
    }

    public ShoppingItem get(long itemId) {
        return requiredItem(itemId);
    }

    public ShoppingItem create(String name, String unit, Long manualPriceCents,
                               boolean printable) {
        if (printable &&
                repository.countPrintableActive() >= ShoppingItemCode.MAX_PRINTED_ITEMS) {
            throw new IllegalArgumentException(
                    "A página impressa já possui o limite de 50 categorias");
        }
        int position = printable ? firstAvailablePosition() : nextDisplayOrder();
        String code = printable ? ShoppingItemCode.forPosition(position) :
                nonPrintableCode();
        long id = repository.create(code, name, unit, 0, manualPriceCents,
                position, printable);
        return repository.findById(id);
    }

    public ShoppingItem update(long itemId, String name, String unit,
                               Long manualPriceCents,
                               boolean printable) {
        ShoppingItem current = requiredItem(itemId);
        if (printable && !current.printable &&
                repository.countPrintableActive() >= ShoppingItemCode.MAX_PRINTED_ITEMS) {
            throw new IllegalArgumentException(
                    "A página impressa já possui o limite de 50 categorias");
        }
        String code = current.internalCode;
        if (printable && !ShoppingItemCode.isValid(code)) {
            code = ShoppingItemCode.forPosition(firstAvailablePosition());
        }
        if (!repository.update(itemId, code, name, unit, manualPriceCents, printable)) {
            throw new IllegalArgumentException("Categoria não encontrada");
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
                    "O produto não está associado a esta categoria");
        }
        return requiredItem(itemId);
    }

    public ShoppingItem updateProductUnits(long itemId, List<Long> productIds, String unit) {
        requiredItem(itemId);
        repository.updateProductUnits(itemId, productIds, unit);
        return requiredItem(itemId);
    }

    private ShoppingItem requiredItem(long itemId) {
        ShoppingItem item = repository.findById(itemId);
        if (item == null) throw new IllegalArgumentException("Categoria não encontrada");
        return item;
    }

    private int nextDisplayOrder() {
        int order = 0;
        for (ShoppingItem item : repository.listAll()) {
            order = Math.max(order, item.displayOrder);
        }
        return order + 1;
    }

    private String nonPrintableCode() {
        long candidate = System.currentTimeMillis();
        String code = "CATEGORY:" + candidate;
        while (repository.codeExists(code)) {
            candidate++;
            code = "CATEGORY:" + candidate;
        }
        return code;
    }

    private int firstAvailablePosition() {
        for (int position = 1; position <= ShoppingItemCode.MAX_PRINTED_ITEMS; position++) {
            if (!repository.codeExists(ShoppingItemCode.forPosition(position))) return position;
        }
        throw new IllegalArgumentException("Não há código interno disponível");
    }
}
