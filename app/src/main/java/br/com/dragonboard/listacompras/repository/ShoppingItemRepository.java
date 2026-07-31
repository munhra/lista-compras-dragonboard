package br.com.dragonboard.listacompras.repository;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ProductPurchaseSource;
import br.com.dragonboard.listacompras.ShoppingDb;
import br.com.dragonboard.listacompras.ShoppingItem;
import br.com.dragonboard.listacompras.UnitNormalizer;

import java.util.ArrayList;
import java.util.List;

public final class ShoppingItemRepository {
    private static final String ITEM_SELECT =
            "SELECT s.id, s.internal_code, s.name, s.price_cents, " +
                    "s.brand, s.category, " +
                    "s.unit, s.display_order, s.active, s.printable, " +
                    "(SELECT link.product_id FROM shopping_item_products link " +
                    "WHERE link.shopping_item_id = s.id " +
                    "ORDER BY link.preference_order, link.product_id LIMIT 1), " +
                    "history.average_paid_price_cents, " +
                    "COALESCE(history.historical_price_count, 0), " +
                    "s.manual_price_cents " +
                    "FROM shopping_items s LEFT JOIN (" +
                    "SELECT link.shopping_item_id, " +
                    "CAST(ROUND(AVG(items.unit_price_cents)) AS INTEGER) " +
                    "AS average_paid_price_cents, COUNT(*) AS historical_price_count " +
                    "FROM shopping_item_products link " +
                    "JOIN products history_product ON history_product.id = link.product_id " +
                    "JOIN purchase_items items ON items.product_id = link.product_id " +
                    "JOIN purchases purchase_history " +
                    "ON purchase_history.id = items.purchase_id " +
                    "WHERE purchase_history.archived_at IS NULL AND " +
                    "CASE WHEN items.unit IS NULL OR length(trim(items.unit)) = 0 THEN 'UN' " +
                    "WHEN upper(trim(items.unit)) = 'UN0001' THEN 'UN' " +
                    "WHEN upper(trim(items.unit)) = 'KG0001' THEN 'KG' " +
                    "ELSE upper(trim(items.unit)) END = " +
                    "CASE WHEN history_product.unit IS NULL OR " +
                    "length(trim(history_product.unit)) = 0 THEN 'UN' " +
                    "WHEN upper(trim(history_product.unit)) = 'UN0001' THEN 'UN' " +
                    "WHEN upper(trim(history_product.unit)) = 'KG0001' THEN 'KG' " +
                    "ELSE upper(trim(history_product.unit)) END " +
                    "GROUP BY link.shopping_item_id" +
                    ") history ON history.shopping_item_id = s.id ";

    private final ShoppingDb helper;

    public ShoppingItemRepository(ShoppingDb helper) {
        this.helper = helper;
    }

    public List<ShoppingItem> listAll() {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor cursor = db.rawQuery(ITEM_SELECT +
                "ORDER BY s.name COLLATE LOCALIZED, s.id", null);
        try {
            List<ShoppingItem> items = new ArrayList<ShoppingItem>();
            while (cursor.moveToNext()) items.add(readItem(db, cursor));
            return items;
        } finally {
            cursor.close();
        }
    }

    public ShoppingItem findById(long itemId) {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor cursor = db.rawQuery(ITEM_SELECT + "WHERE s.id = ?",
                new String[]{String.valueOf(itemId)});
        try {
            return cursor.moveToFirst() ? readItem(db, cursor) : null;
        } finally {
            cursor.close();
        }
    }

    public int countPrintableActive() {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM shopping_items " +
                        "WHERE active = 1 AND printable = 1", null);
        try {
            cursor.moveToFirst();
            return cursor.getInt(0);
        } finally {
            cursor.close();
        }
    }

    public boolean codeExists(String internalCode) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT 1 FROM shopping_items WHERE internal_code = ? LIMIT 1",
                new String[]{internalCode});
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    public long create(String internalCode, String name, String unit, long priceCents,
                       Long manualPriceCents, int displayOrder, boolean printable) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put("internal_code", internalCode);
        values.put("name", requireText(name, "Nome do item inválido"));
        values.put("price_cents", requirePrice(priceCents));
        putNullablePrice(values, "manual_price_cents", manualPriceCents);
        values.putNull("brand");
        values.putNull("category");
        values.put("unit", normalizeUnit(unit));
        values.put("display_order", displayOrder);
        values.put("active", 1);
        values.put("printable", printable ? 1 : 0);
        values.put("created_at", now);
        values.put("updated_at", now);
        return helper.getWritableDatabase().insertOrThrow("shopping_items", null, values);
    }

    public boolean update(long itemId, String internalCode, String name,
                          String unit, Long manualPriceCents, boolean printable) {
        ContentValues values = new ContentValues();
        values.put("name", requireText(name, "Nome do item inválido"));
        putNullablePrice(values, "manual_price_cents", manualPriceCents);
        values.put("internal_code", requireText(internalCode, "Código interno inválido"));
        values.putNull("brand");
        values.putNull("category");
        values.put("unit", normalizeUnit(unit));
        values.put("updated_at", System.currentTimeMillis());
        values.put("printable", printable ? 1 : 0);
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            boolean updated = db.update("shopping_items", values, "id = ?",
                    new String[]{String.valueOf(itemId)}) == 1;
            if (updated) {
                ContentValues product = new ContentValues();
                product.put("category", requireText(name, "Nome da categoria inválido"));
                db.update("products", product,
                        "id IN (SELECT product_id FROM shopping_item_products " +
                                "WHERE shopping_item_id = ?)",
                        new String[]{String.valueOf(itemId)});
            }
            db.setTransactionSuccessful();
            return updated;
        } finally {
            db.endTransaction();
        }
    }

    public boolean associateProduct(long itemId, long productId) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor owner = null;
        Cursor nextOrder = null;
        try {
            requireExists(db, "shopping_items", itemId, "Categoria não encontrada");
            requireExists(db, "products", productId, "Produto não encontrado");
            owner = db.rawQuery(
                    "SELECT shopping_item_id FROM shopping_item_products WHERE product_id = ?",
                    new String[]{String.valueOf(productId)});
            if (owner.moveToFirst()) {
                if (owner.getLong(0) == itemId) {
                    db.setTransactionSuccessful();
                    return false;
                }
                throw new IllegalArgumentException(
                        "Produto já associado a outra categoria");
            }
            nextOrder = db.rawQuery(
                    "SELECT COALESCE(MAX(preference_order), 0) + 1 " +
                            "FROM shopping_item_products WHERE shopping_item_id = ?",
                    new String[]{String.valueOf(itemId)});
            nextOrder.moveToFirst();
            ContentValues values = new ContentValues();
            values.put("shopping_item_id", itemId);
            values.put("product_id", productId);
            values.put("preference_order", nextOrder.getInt(0));
            values.put("linked_at", System.currentTimeMillis());
            db.insertOrThrow("shopping_item_products", null, values);
            updateProductCategoryText(db, productId, itemId);
            db.setTransactionSuccessful();
            return true;
        } finally {
            if (nextOrder != null) nextOrder.close();
            if (owner != null) owner.close();
            db.endTransaction();
        }
    }

    public boolean removeProduct(long itemId, long productId) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            boolean removed = db.delete(
                    "shopping_item_products", "shopping_item_id = ? AND product_id = ?",
                    new String[]{String.valueOf(itemId), String.valueOf(productId)}) == 1;
            if (removed) {
                ContentValues product = new ContentValues();
                product.putNull("category");
                db.update("products", product, "id = ?",
                        new String[]{String.valueOf(productId)});
            }
            db.setTransactionSuccessful();
            return removed;
        } finally {
            db.endTransaction();
        }
    }

    public boolean setPrimaryProduct(long itemId, long productId) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor association = null;
        try {
            association = db.rawQuery(
                    "SELECT 1 FROM shopping_item_products " +
                            "WHERE shopping_item_id = ? AND product_id = ?",
                    new String[]{String.valueOf(itemId), String.valueOf(productId)});
            if (!association.moveToFirst()) return false;

            db.execSQL("UPDATE shopping_item_products " +
                            "SET preference_order = preference_order + 1 " +
                            "WHERE shopping_item_id = ?",
                    new Object[]{itemId});
            ContentValues primary = new ContentValues();
            primary.put("preference_order", 0);
            db.update("shopping_item_products", primary,
                    "shopping_item_id = ? AND product_id = ?",
                    new String[]{String.valueOf(itemId), String.valueOf(productId)});
            ContentValues item = new ContentValues();
            item.put("updated_at", System.currentTimeMillis());
            db.update("shopping_items", item, "id = ?",
                    new String[]{String.valueOf(itemId)});
            db.setTransactionSuccessful();
            return true;
        } finally {
            if (association != null) association.close();
            db.endTransaction();
        }
    }

    public int updateProductUnits(long itemId, List<Long> productIds, String unit) {
        if (productIds == null || productIds.isEmpty()) {
            throw new IllegalArgumentException("Selecione ao menos um produto");
        }
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor association = null;
        try {
            requireExists(db, "shopping_items", itemId, "Categoria n\u00e3o encontrada");
            String normalizedUnit = normalizeUnit(unit);
            long now = System.currentTimeMillis();
            int updated = 0;
            for (Long productId : productIds) {
                if (productId == null || productId <= 0) {
                    throw new IllegalArgumentException("Produto inv\u00e1lido");
                }
                association = db.rawQuery(
                        "SELECT 1 FROM shopping_item_products " +
                                "WHERE shopping_item_id = ? AND product_id = ?",
                        new String[]{String.valueOf(itemId), String.valueOf(productId)});
                if (!association.moveToFirst()) {
                    throw new IllegalArgumentException(
                            "Um produto selecionado n\u00e3o pertence a esta categoria");
                }
                association.close();
                association = null;
                ContentValues product = new ContentValues();
                product.put("unit", normalizedUnit);
                product.put("updated_at", now);
                updated += db.update("products", product, "id = ?",
                        new String[]{String.valueOf(productId)});
            }
            ContentValues category = new ContentValues();
            category.put("updated_at", now);
            db.update("shopping_items", category, "id = ?",
                    new String[]{String.valueOf(itemId)});
            db.setTransactionSuccessful();
            return updated;
        } finally {
            if (association != null) association.close();
            db.endTransaction();
        }
    }

    private ShoppingItem readItem(SQLiteDatabase db, Cursor cursor) {
        long itemId = cursor.getLong(0);
        Long primaryProductId = cursor.isNull(10) ? null : cursor.getLong(10);
        Long averagePaidPriceCents = cursor.isNull(11) ? null : cursor.getLong(11);
        return new ShoppingItem(
                itemId, cursor.getString(1), cursor.getString(2), cursor.getLong(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getInt(7), cursor.getInt(8) == 1, cursor.getInt(9) == 1,
                primaryProductId, averagePaidPriceCents, cursor.getInt(12),
                cursor.isNull(13) ? null : cursor.getLong(13),
                findProducts(db, itemId));
    }

    public List<ShoppingItem> search(String query, int limit) {
        String term = "%" + escapeLike(query == null ? "" : query.trim()) + "%";
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                ITEM_SELECT + "WHERE s.active = 1 AND " +
                        "(s.name LIKE ? ESCAPE '\\' OR s.internal_code LIKE ? ESCAPE '\\' " +
                        "OR EXISTS (SELECT 1 FROM shopping_item_products search_link " +
                        "JOIN products search_product ON search_product.id = search_link.product_id " +
                        "WHERE search_link.shopping_item_id = s.id AND " +
                        "(search_product.name LIKE ? ESCAPE '\\' OR " +
                        "search_product.brand LIKE ? ESCAPE '\\')) " +
                        "OR EXISTS (SELECT 1 FROM shopping_item_products receipt_link " +
                        "JOIN purchase_items receipt_item " +
                        "ON receipt_item.product_id = receipt_link.product_id " +
                        "WHERE receipt_link.shopping_item_id = s.id " +
                        "AND receipt_item.receipt_description LIKE ? ESCAPE '\\')) " +
                        "ORDER BY s.name COLLATE LOCALIZED, s.id LIMIT " +
                        Math.max(1, Math.min(limit, 50)),
                new String[]{term, term, term, term, term});
        try {
            List<ShoppingItem> categories = new ArrayList<ShoppingItem>();
            while (cursor.moveToNext()) {
                categories.add(readItem(helper.getReadableDatabase(), cursor));
            }
            return categories;
        } finally {
            cursor.close();
        }
    }

    public boolean isPrintable(long itemId) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT printable FROM shopping_items WHERE id = ? AND active = 1",
                new String[]{String.valueOf(itemId)});
        try {
            return cursor.moveToFirst() && cursor.getInt(0) == 1;
        } finally {
            cursor.close();
        }
    }

    private void updateProductCategoryText(SQLiteDatabase db, long productId, long itemId) {
        Cursor category = db.rawQuery(
                "SELECT name FROM shopping_items WHERE id = ?",
                new String[]{String.valueOf(itemId)});
        try {
            category.moveToFirst();
            ContentValues values = new ContentValues();
            values.put("category", category.getString(0));
            db.update("products", values, "id = ?",
                    new String[]{String.valueOf(productId)});
        } finally {
            category.close();
        }
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private List<Product> findProducts(SQLiteDatabase db, long itemId) {
        Cursor cursor = db.rawQuery(
                "SELECT p.id, COALESCE(" +
                        "(SELECT g.gtin FROM product_gtins g WHERE g.product_id = p.id " +
                        "ORDER BY g.is_primary DESC, g.gtin LIMIT 1), " +
                        "(SELECT l.code FROM product_local_codes l WHERE l.product_id = p.id " +
                        "ORDER BY l.code LIMIT 1)), p.name, p.price_cents, p.brand, p.category, " +
                        "p.unit FROM shopping_item_products link " +
                        "JOIN products p ON p.id = link.product_id " +
                        "WHERE link.shopping_item_id = ? " +
                        "ORDER BY CASE WHEN link.preference_order = 0 THEN 0 ELSE 1 END, " +
                        "p.name COLLATE LOCALIZED, p.id",
                new String[]{String.valueOf(itemId)});
        try {
            List<Product> products = new ArrayList<Product>();
            while (cursor.moveToNext()) {
                long productId = cursor.getLong(0);
                products.add(new Product(cursor.getLong(0), cursor.getString(1),
                        cursor.getString(2), cursor.getLong(3), cursor.getString(4),
                        cursor.getString(5), cursor.getString(6),
                        findPurchaseSources(db, productId)));
            }
            return products;
        } finally {
            cursor.close();
        }
    }

    private List<ProductPurchaseSource> findPurchaseSources(
            SQLiteDatabase db, long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT m.id, m.cnpj, m.name, i.merchant_code, " +
                        "i.receipt_description, COUNT(*) " +
                        "FROM purchase_items i " +
                        "JOIN purchases purchase_history ON purchase_history.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = purchase_history.merchant_id " +
                        "WHERE i.product_id = ? " +
                        "GROUP BY m.id, m.cnpj, m.name, i.merchant_code, i.receipt_description " +
                        "ORDER BY m.name COLLATE LOCALIZED, " +
                        "i.receipt_description COLLATE LOCALIZED, i.merchant_code",
                new String[]{String.valueOf(productId)});
        try {
            List<ProductPurchaseSource> sources =
                    new ArrayList<ProductPurchaseSource>();
            while (cursor.moveToNext()) {
                sources.add(new ProductPurchaseSource(
                        cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                        cursor.getString(3), cursor.getString(4), cursor.getInt(5)));
            }
            return sources;
        } finally {
            cursor.close();
        }
    }

    private void requireExists(SQLiteDatabase db, String table, long id, String message) {
        Cursor cursor = db.rawQuery("SELECT 1 FROM " + table + " WHERE id = ?",
                new String[]{String.valueOf(id)});
        try {
            if (!cursor.moveToFirst()) throw new IllegalArgumentException(message);
        } finally {
            cursor.close();
        }
    }

    private String requireText(String value, String message) {
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException(message);
        }
        return value.trim();
    }

    private long requirePrice(long value) {
        if (value < 0) throw new IllegalArgumentException("Preço planejado inválido");
        return value;
    }

    private void putNullablePrice(ContentValues values, String column, Long value) {
        if (value == null) {
            values.putNull(column);
        } else {
            values.put(column, requirePrice(value));
        }
    }

    private String normalizeUnit(String unit) {
        return UnitNormalizer.normalize(unit);
    }

    private String emptyToNull(String value) {
        return value == null || value.trim().length() == 0 ? null : value.trim();
    }
}
