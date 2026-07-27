package br.com.dragonboard.listacompras.repository;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ShoppingDb;
import br.com.dragonboard.listacompras.ShoppingItem;

import java.util.ArrayList;
import java.util.List;

public final class ShoppingItemRepository {
    private static final String ITEM_SELECT =
            "SELECT s.id, s.internal_code, s.name, s.price_cents, s.brand, s.category, " +
                    "s.unit, s.display_order, s.active, " +
                    "(SELECT link.product_id FROM shopping_item_products link " +
                    "WHERE link.shopping_item_id = s.id " +
                    "ORDER BY link.preference_order, link.product_id LIMIT 1), " +
                    "history.average_paid_price_cents, " +
                    "COALESCE(history.historical_price_count, 0) " +
                    "FROM shopping_items s LEFT JOIN (" +
                    "SELECT link.shopping_item_id, " +
                    "CAST(ROUND(AVG(items.unit_price_cents)) AS INTEGER) " +
                    "AS average_paid_price_cents, COUNT(*) AS historical_price_count " +
                    "FROM shopping_item_products link " +
                    "JOIN purchase_items items ON items.product_id = link.product_id " +
                    "JOIN purchases purchase_history " +
                    "ON purchase_history.id = items.purchase_id " +
                    "WHERE purchase_history.archived_at IS NULL " +
                    "GROUP BY link.shopping_item_id" +
                    ") history ON history.shopping_item_id = s.id ";

    private final ShoppingDb helper;

    public ShoppingItemRepository(ShoppingDb helper) {
        this.helper = helper;
    }

    public List<ShoppingItem> listAll() {
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor cursor = db.rawQuery(ITEM_SELECT +
                "ORDER BY s.active DESC, s.display_order, s.name COLLATE NOCASE", null);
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

    public int countActive() {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM shopping_items WHERE active = 1", null);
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

    public long create(String internalCode, String name, String brand, String category,
                       String unit, long priceCents, int displayOrder) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put("internal_code", internalCode);
        values.put("name", requireText(name, "Nome do item inválido"));
        values.put("price_cents", requirePrice(priceCents));
        values.put("brand", emptyToNull(brand));
        values.put("category", emptyToNull(category));
        values.put("unit", normalizeUnit(unit));
        values.put("display_order", displayOrder);
        values.put("active", 1);
        values.put("created_at", now);
        values.put("updated_at", now);
        return helper.getWritableDatabase().insertOrThrow("shopping_items", null, values);
    }

    public boolean update(long itemId, String name, String brand, String category,
                          String unit, long priceCents) {
        ContentValues values = new ContentValues();
        values.put("name", requireText(name, "Nome do item inválido"));
        values.put("price_cents", requirePrice(priceCents));
        values.put("brand", emptyToNull(brand));
        values.put("category", emptyToNull(category));
        values.put("unit", normalizeUnit(unit));
        values.put("updated_at", System.currentTimeMillis());
        return helper.getWritableDatabase().update("shopping_items", values, "id = ?",
                new String[]{String.valueOf(itemId)}) == 1;
    }

    public boolean associateProduct(long itemId, long productId) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor owner = null;
        Cursor nextOrder = null;
        try {
            requireExists(db, "shopping_items", itemId, "Item planejado não encontrado");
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
                        "Produto já associado a outro item planejado");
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
            db.setTransactionSuccessful();
            return true;
        } finally {
            if (nextOrder != null) nextOrder.close();
            if (owner != null) owner.close();
            db.endTransaction();
        }
    }

    public boolean removeProduct(long itemId, long productId) {
        return helper.getWritableDatabase().delete(
                "shopping_item_products", "shopping_item_id = ? AND product_id = ?",
                new String[]{String.valueOf(itemId), String.valueOf(productId)}) == 1;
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

    private ShoppingItem readItem(SQLiteDatabase db, Cursor cursor) {
        long itemId = cursor.getLong(0);
        Long primaryProductId = cursor.isNull(9) ? null : cursor.getLong(9);
        Long averagePaidPriceCents = cursor.isNull(10) ? null : cursor.getLong(10);
        return new ShoppingItem(
                itemId, cursor.getString(1), cursor.getString(2), cursor.getLong(3),
                cursor.getString(4), cursor.getString(5), cursor.getString(6),
                cursor.getInt(7), cursor.getInt(8) == 1, primaryProductId,
                averagePaidPriceCents, cursor.getInt(11), findProducts(db, itemId));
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
                        "ORDER BY link.preference_order, p.name COLLATE NOCASE",
                new String[]{String.valueOf(itemId)});
        try {
            List<Product> products = new ArrayList<Product>();
            while (cursor.moveToNext()) {
                products.add(new Product(cursor.getLong(0), cursor.getString(1),
                        cursor.getString(2), cursor.getLong(3), cursor.getString(4),
                        cursor.getString(5), cursor.getString(6)));
            }
            return products;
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

    private String normalizeUnit(String unit) {
        return unit == null || unit.trim().length() == 0 ? "un" : unit.trim();
    }

    private String emptyToNull(String value) {
        return value == null || value.trim().length() == 0 ? null : value.trim();
    }
}
