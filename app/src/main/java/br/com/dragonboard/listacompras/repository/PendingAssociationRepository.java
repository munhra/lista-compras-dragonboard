package br.com.dragonboard.listacompras.repository;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.AssociationResult;
import br.com.dragonboard.listacompras.GtinValidator;
import br.com.dragonboard.listacompras.PendingPurchaseItem;
import br.com.dragonboard.listacompras.UnitNormalizer;
import br.com.dragonboard.listacompras.ShoppingDb;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class PendingAssociationRepository {
    private final ShoppingDb helper;

    public PendingAssociationRepository(ShoppingDb helper) {
        this.helper = helper;
    }

    public List<PendingPurchaseItem> listPending(int limit, int offset) {
        return listPending("", limit, offset);
    }

    public List<PendingPurchaseItem> listPending(String query, int limit, int offset) {
        return listReceiptItems(query, false, limit, offset);
    }

    public List<PendingPurchaseItem> listReceiptItems(String query,
                                                      boolean includeAssociated,
                                                      int limit, int offset) {
        if (limit < 1) throw new IllegalArgumentException("Limite inválido");
        if (offset < 0) throw new IllegalArgumentException("Offset inválido");
        String term = query == null ? "" : query.trim();
        List<String> arguments = new ArrayList<String>();
        String filter = receiptItemFilter(term, arguments);
        arguments.add(String.valueOf(limit));
        arguments.add(String.valueOf(offset));
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT i.id, n.id, n.access_key, m.cnpj, m.name, n.issued_at, " +
                        "n.created_at, i.merchant_code, i.reported_gtin, " +
                        "i.receipt_description, i.quantity, i.unit, i.unit_price_cents, " +
                        "i.discount_cents, i.total_cents, p.id, p.name, " +
                        "category_item.id, category_item.name " +
                        "FROM purchase_items i " +
                        "JOIN purchases n ON n.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = n.merchant_id " +
                        "LEFT JOIN products p ON p.id = i.product_id " +
                        "LEFT JOIN shopping_item_products category_link " +
                        "ON category_link.product_id = p.id " +
                        "LEFT JOIN shopping_items category_item " +
                        "ON category_item.id = category_link.shopping_item_id " +
                        "WHERE n.archived_at IS NULL " +
                        (includeAssociated ? "" : "AND i.product_id IS NULL ") + filter +
                        "ORDER BY i.receipt_description COLLATE LOCALIZED, " +
                        "m.name COLLATE LOCALIZED, " +
                        "COALESCE(n.issued_at, n.created_at) DESC, i.id DESC " +
                        "LIMIT ? OFFSET ?",
                arguments.toArray(new String[arguments.size()]));
        try {
            List<PendingPurchaseItem> items = new ArrayList<PendingPurchaseItem>();
            while (cursor.moveToNext()) {
                items.add(readReceiptItem(cursor));
            }
            return items;
        } finally {
            cursor.close();
        }
    }

    public long countPending() {
        return countPending("");
    }

    public long countPending(String query) {
        return countReceiptItems(query, false);
    }

    public long countReceiptItems(String query, boolean includeAssociated) {
        String term = query == null ? "" : query.trim();
        List<String> arguments = new ArrayList<String>();
        String filter = receiptItemFilter(term, arguments);
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM purchase_items i " +
                        "JOIN purchases n ON n.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = n.merchant_id " +
                        "LEFT JOIN products p ON p.id = i.product_id " +
                        "LEFT JOIN shopping_item_products category_link " +
                        "ON category_link.product_id = p.id " +
                        "LEFT JOIN shopping_items category_item " +
                        "ON category_item.id = category_link.shopping_item_id " +
                        "WHERE n.archived_at IS NULL " +
                        (includeAssociated ? "" : "AND i.product_id IS NULL ") + filter,
                arguments.toArray(new String[arguments.size()]));
        try {
            cursor.moveToFirst();
            return cursor.getLong(0);
        } finally {
            cursor.close();
        }
    }

    private String receiptItemFilter(String query, List<String> arguments) {
        if (query.length() == 0) return "";
        String pattern = "%" + escapeLike(query) + "%";
        for (int index = 0; index < 8; index++) arguments.add(pattern);
        return "AND (i.receipt_description LIKE ? ESCAPE '\\' OR " +
                "i.merchant_code LIKE ? ESCAPE '\\' OR " +
                "i.reported_gtin LIKE ? ESCAPE '\\' OR " +
                "m.name LIKE ? ESCAPE '\\' OR m.cnpj LIKE ? ESCAPE '\\' OR " +
                "n.access_key LIKE ? ESCAPE '\\' OR " +
                "p.name LIKE ? ESCAPE '\\' OR " +
                "category_item.name LIKE ? ESCAPE '\\') ";
    }

    public List<PendingPurchaseItem> searchPending(String query, int limit) {
        int safeLimit = Math.max(1, Math.min(limit, 20));
        String pattern = "%" + escapeLike(query == null ? "" : query.trim()) + "%";
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT i.id, n.id, n.access_key, m.cnpj, m.name, n.issued_at, " +
                        "n.created_at, i.merchant_code, i.reported_gtin, " +
                        "i.receipt_description, i.quantity, i.unit, i.unit_price_cents, " +
                        "i.discount_cents, i.total_cents " +
                        "FROM purchase_items i " +
                        "JOIN purchases n ON n.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = n.merchant_id " +
                        "WHERE n.archived_at IS NULL AND i.product_id IS NULL AND (" +
                        "i.receipt_description LIKE ? ESCAPE '\\' OR " +
                        "i.reported_gtin LIKE ? ESCAPE '\\' OR " +
                        "i.merchant_code LIKE ? ESCAPE '\\' OR " +
                        "m.name LIKE ? ESCAPE '\\') " +
                        "ORDER BY i.receipt_description COLLATE LOCALIZED, " +
                        "m.name COLLATE LOCALIZED, " +
                        "COALESCE(n.issued_at, n.created_at) DESC, i.id DESC LIMIT ?",
                new String[]{pattern, pattern, pattern, pattern,
                        String.valueOf(safeLimit * 4)});
        try {
            List<PendingPurchaseItem> items = new ArrayList<PendingPurchaseItem>();
            Set<String> identities = new HashSet<String>();
            while (cursor.moveToNext() && items.size() < safeLimit) {
                PendingPurchaseItem item = readPendingItem(cursor);
                if (identities.add(candidateIdentity(item))) items.add(item);
            }
            return items;
        } finally {
            cursor.close();
        }
    }

    public AssociationResult associate(long itemId, long productId) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            PendingContext item = requirePendingItem(db, itemId);
            String productName = requireProductName(db, productId);
            registerCodes(db, item, productId);
            int linkedCount = linkMatchingPendingItems(db, item, productId);
            db.setTransactionSuccessful();
            return new AssociationResult(productId, productName, linkedCount, false);
        } finally {
            db.endTransaction();
        }
    }

    public AssociationResult createProductAndAssociate(long itemId, String name,
                                                       String brand, Long categoryId,
                                                       String unit) {
        return createProductAndAssociate(itemId, categoryId, name, brand, unit);
    }

    public AssociationResult createProductAndAssociateShoppingItem(
            long itemId, long shoppingItemId, String name, String brand,
            String unit) {
        if (shoppingItemId <= 0) {
            throw new IllegalArgumentException("Categoria inválida");
        }
        return createProductAndAssociate(itemId, shoppingItemId,
                name, brand, unit);
    }

    private AssociationResult createProductAndAssociate(long itemId, Long shoppingItemId,
                                                        String name, String brand,
                                                        String unit) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            PendingContext item = requirePendingItem(db, itemId);
            if (shoppingItemId != null) requireActiveShoppingItem(db, shoppingItemId);
            String productName = requireText(name, "Nome do produto obrigatório");
            long now = System.currentTimeMillis();
            ContentValues product = new ContentValues();
            product.put("name", productName);
            product.put("price_cents", 0);
            putNullable(product, "brand", brand);
            product.putNull("category");
            product.put("unit", normalizeUnit(unit, item.unit));
            product.put("created_at", now);
            product.put("updated_at", now);
            long productId = db.insertOrThrow("products", null, product);
            ContentValues origin = new ContentValues();
            origin.put("product_id", productId);
            origin.put("purchase_item_id", item.itemId);
            origin.put("created_at", now);
            db.insertOrThrow("product_creation_origins", null, origin);
            registerCodes(db, item, productId);
            int linkedCount = linkMatchingPendingItems(db, item, productId);
            if (shoppingItemId != null) {
                linkProductToShoppingItem(db, shoppingItemId, productId);
            }
            db.setTransactionSuccessful();
            return new AssociationResult(productId, productName, linkedCount, true);
        } finally {
            db.endTransaction();
        }
    }

    private void requireActiveShoppingItem(SQLiteDatabase db, long shoppingItemId) {
        Cursor cursor = db.rawQuery(
                "SELECT 1 FROM shopping_items WHERE id = ? AND active = 1",
                new String[]{String.valueOf(shoppingItemId)});
        try {
            if (!cursor.moveToFirst()) {
                throw new IllegalArgumentException("Categoria não encontrada");
            }
        } finally {
            cursor.close();
        }
    }

    private void linkProductToShoppingItem(SQLiteDatabase db, long shoppingItemId,
                                           long productId) {
        Cursor order = db.rawQuery(
                "SELECT COALESCE(MAX(preference_order), 0) + 1 " +
                        "FROM shopping_item_products WHERE shopping_item_id = ?",
                new String[]{String.valueOf(shoppingItemId)});
        try {
            order.moveToFirst();
            ContentValues values = new ContentValues();
            values.put("shopping_item_id", shoppingItemId);
            values.put("product_id", productId);
            values.put("preference_order", order.getInt(0));
            values.put("linked_at", System.currentTimeMillis());
            db.insertOrThrow("shopping_item_products", null, values);
            ContentValues product = new ContentValues();
            product.put("category", categoryName(db, shoppingItemId));
            db.update("products", product, "id = ?",
                    new String[]{String.valueOf(productId)});
        } finally {
            order.close();
        }
    }

    private String categoryName(SQLiteDatabase db, long shoppingItemId) {
        Cursor cursor = db.rawQuery(
                "SELECT name FROM shopping_items WHERE id = ?",
                new String[]{String.valueOf(shoppingItemId)});
        try {
            if (!cursor.moveToFirst()) {
                throw new IllegalArgumentException("Categoria não encontrada");
            }
            return cursor.getString(0);
        } finally {
            cursor.close();
        }
    }

    private PendingContext requirePendingItem(SQLiteDatabase db, long itemId) {
        if (itemId <= 0) throw new IllegalArgumentException("Item pendente inválido");
        Cursor cursor = db.rawQuery(
                "SELECT i.merchant_code, i.reported_gtin, i.unit, n.merchant_id, " +
                        "m.cnpj, m.name FROM purchase_items i " +
                        "JOIN purchases n ON n.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = n.merchant_id " +
                        "WHERE i.id = ? AND i.product_id IS NULL " +
                        "AND n.archived_at IS NULL",
                new String[]{String.valueOf(itemId)});
        try {
            if (!cursor.moveToFirst()) {
                throw new IllegalArgumentException(
                        "Item não encontrado ou já associado");
            }
            return new PendingContext(itemId, cursor.getString(0), cursor.getString(1),
                    cursor.getString(2), cursor.getLong(3), cursor.getString(4),
                    cursor.getString(5));
        } finally {
            cursor.close();
        }
    }

    private String requireProductName(SQLiteDatabase db, long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        Cursor cursor = db.rawQuery("SELECT name FROM products WHERE id = ?",
                new String[]{String.valueOf(productId)});
        try {
            if (!cursor.moveToFirst()) throw new IllegalArgumentException("Produto não encontrado");
            return cursor.getString(0);
        } finally {
            cursor.close();
        }
    }

    private void registerCodes(SQLiteDatabase db, PendingContext item, long productId) {
        if (item.reportedGtin != null && item.reportedGtin.trim().length() > 0) {
            String gtin = GtinValidator.normalize(item.reportedGtin);
            assertCodeOwner(db, "product_gtins", "gtin", gtin, productId,
                    "GTIN já associado a outro produto");
            boolean makePrimary = !hasPrimaryGtin(db, productId);
            ContentValues values = new ContentValues();
            values.put("gtin", gtin);
            values.put("product_id", productId);
            values.put("is_primary", makePrimary ? 1 : 0);
            values.put("created_at", System.currentTimeMillis());
            db.insertWithOnConflict("product_gtins", null, values,
                    SQLiteDatabase.CONFLICT_IGNORE);
            if (makePrimary) {
                ContentValues primary = new ContentValues();
                primary.put("is_primary", 1);
                db.update("product_gtins", primary, "product_id = ? AND gtin = ?",
                        new String[]{String.valueOf(productId), gtin});
            }
        }
        if (item.merchantCode != null && item.merchantCode.trim().length() > 0) {
            String code = item.merchantCode.trim();
            Cursor cursor = db.rawQuery(
                    "SELECT product_id FROM merchant_product_codes " +
                            "WHERE merchant_id = ? AND merchant_code = ?",
                    new String[]{String.valueOf(item.merchantId), code});
            try {
                if (cursor.moveToFirst() && cursor.getLong(0) != productId) {
                    throw new IllegalArgumentException(
                            "Código deste estabelecimento já associado a outro produto");
                }
            } finally {
                cursor.close();
            }
            ContentValues association = new ContentValues();
            association.put("merchant_id", item.merchantId);
            association.put("merchant_code", code);
            association.put("product_id", productId);
            association.put("confirmed_at", System.currentTimeMillis());
            db.insertWithOnConflict("merchant_product_codes", null, association,
                    SQLiteDatabase.CONFLICT_IGNORE);
        }
    }

    private boolean hasPrimaryGtin(SQLiteDatabase db, long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT 1 FROM product_gtins " +
                        "WHERE product_id = ? AND is_primary = 1 LIMIT 1",
                new String[]{String.valueOf(productId)});
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    private void assertCodeOwner(SQLiteDatabase db, String table, String column,
                                 String code, long productId, String conflictMessage) {
        Cursor cursor = db.rawQuery(
                "SELECT product_id FROM " + table + " WHERE " + column + " = ?",
                new String[]{code});
        try {
            if (cursor.moveToFirst() && cursor.getLong(0) != productId) {
                throw new IllegalArgumentException(conflictMessage);
            }
        } finally {
            cursor.close();
        }
    }

    private int linkMatchingPendingItems(SQLiteDatabase db, PendingContext item,
                                         long productId) {
        StringBuilder where = new StringBuilder(
                "product_id IS NULL AND purchase_id IN " +
                        "(SELECT id FROM purchases WHERE archived_at IS NULL) AND (id = ?");
        List<String> arguments = new ArrayList<String>();
        arguments.add(String.valueOf(item.itemId));
        if (item.reportedGtin != null && item.reportedGtin.trim().length() > 0) {
            where.append(" OR reported_gtin = ?");
            arguments.add(item.reportedGtin.trim());
        }
        if (item.merchantCode != null && item.merchantCode.trim().length() > 0) {
            where.append(" OR (merchant_code = ? AND purchase_id IN " +
                    "(SELECT id FROM purchases WHERE merchant_id = ?))");
            arguments.add(item.merchantCode.trim());
            arguments.add(String.valueOf(item.merchantId));
        }
        where.append(")");
        ContentValues values = new ContentValues();
        values.put("product_id", productId);
        return db.update("purchase_items", values, where.toString(),
                arguments.toArray(new String[arguments.size()]));
    }

    private String normalizeUnit(String unit, String fallback) {
        String selected = unit != null && unit.trim().length() > 0 ? unit : fallback;
        return UnitNormalizer.normalize(selected);
    }

    private String requireText(String value, String message) {
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private PendingPurchaseItem readPendingItem(Cursor cursor) {
        return new PendingPurchaseItem(
                cursor.getLong(0), cursor.getLong(1), cursor.getString(2),
                cursor.getString(3), cursor.getString(4),
                cursor.isNull(5) ? null : cursor.getLong(5), cursor.getLong(6),
                cursor.getString(7), cursor.getString(8), cursor.getString(9),
                cursor.getString(10), cursor.getString(11), cursor.getLong(12),
                cursor.getLong(13), cursor.getLong(14));
    }

    private PendingPurchaseItem readReceiptItem(Cursor cursor) {
        return new PendingPurchaseItem(
                cursor.getLong(0), cursor.getLong(1), cursor.getString(2),
                cursor.getString(3), cursor.getString(4),
                cursor.isNull(5) ? null : cursor.getLong(5), cursor.getLong(6),
                cursor.getString(7), cursor.getString(8), cursor.getString(9),
                cursor.getString(10), cursor.getString(11), cursor.getLong(12),
                cursor.getLong(13), cursor.getLong(14),
                cursor.isNull(15) ? null : cursor.getLong(15), cursor.getString(16),
                cursor.isNull(17) ? null : cursor.getLong(17), cursor.getString(18));
    }

    private String candidateIdentity(PendingPurchaseItem item) {
        if (item.reportedGtin != null && item.reportedGtin.trim().length() > 0) {
            return "G:" + item.reportedGtin.trim();
        }
        if (item.merchantCode != null && item.merchantCode.trim().length() > 0) {
            return "M:" + item.merchantCnpj + ":" + item.merchantCode.trim();
        }
        return "D:" + item.receiptDescription.trim().toUpperCase();
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private void putNullable(ContentValues values, String column, String value) {
        if (value == null || value.trim().length() == 0) values.putNull(column);
        else values.put(column, value.trim());
    }

    private static final class PendingContext {
        final long itemId;
        final String merchantCode;
        final String reportedGtin;
        final String unit;
        final long merchantId;
        final String merchantCnpj;
        final String merchantName;

        PendingContext(long itemId, String merchantCode, String reportedGtin,
                       String unit, long merchantId, String merchantCnpj,
                       String merchantName) {
            this.itemId = itemId;
            this.merchantCode = merchantCode;
            this.reportedGtin = reportedGtin;
            this.unit = unit;
            this.merchantId = merchantId;
            this.merchantCnpj = merchantCnpj;
            this.merchantName = merchantName;
        }
    }
}
