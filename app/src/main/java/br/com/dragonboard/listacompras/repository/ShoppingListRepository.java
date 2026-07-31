package br.com.dragonboard.listacompras.repository;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.CartItem;
import br.com.dragonboard.listacompras.DashboardSummary;
import br.com.dragonboard.listacompras.GtinValidator;
import br.com.dragonboard.listacompras.ShoppingDb;

import java.util.ArrayList;
import java.util.List;

public final class ShoppingListRepository {
    private static final String EFFECTIVE_PRICE_SQL =
            "COALESCE(s.manual_price_cents, (" +
                    "SELECT CAST(ROUND(AVG(history_item.unit_price_cents)) AS INTEGER) " +
                    "FROM shopping_item_products history_link " +
                    "JOIN purchase_items history_item " +
                    "ON history_item.product_id = history_link.product_id " +
                    "JOIN products history_product " +
                    "ON history_product.id = history_link.product_id " +
                    "JOIN purchases history_purchase " +
                    "ON history_purchase.id = history_item.purchase_id " +
                    "WHERE history_link.shopping_item_id = s.id " +
                    "AND history_purchase.archived_at IS NULL AND " +
                    "CASE WHEN history_item.unit IS NULL OR " +
                    "length(trim(history_item.unit)) = 0 THEN 'UN' " +
                    "WHEN upper(trim(history_item.unit)) = 'UN0001' THEN 'UN' " +
                    "WHEN upper(trim(history_item.unit)) = 'KG0001' THEN 'KG' " +
                    "ELSE upper(trim(history_item.unit)) END = " +
                    "CASE WHEN history_product.unit IS NULL OR " +
                    "length(trim(history_product.unit)) = 0 THEN 'UN' " +
                    "WHEN upper(trim(history_product.unit)) = 'UN0001' THEN 'UN' " +
                    "WHEN upper(trim(history_product.unit)) = 'KG0001' THEN 'KG' " +
                    "ELSE upper(trim(history_product.unit)) END" +
                    "), s.price_cents)";

    private final ShoppingDb helper;

    public ShoppingListRepository(ShoppingDb helper) {
        this.helper = helper;
    }

    public boolean addOrIncrement(String barcode) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor plannedItem = null;
        try {
            plannedItem = findPlannedItem(db, barcode);
            if (!plannedItem.moveToFirst()) return false;
            long listId = getOrCreateOpenListId(db, System.currentTimeMillis());
            long now = System.currentTimeMillis();
            long shoppingItemId = plannedItem.getLong(0);
            ContentValues item = new ContentValues();
            item.put("list_id", listId);
            item.put("shopping_item_id", shoppingItemId);
            item.put("scanned_code", barcode);
            item.put("item_name", plannedItem.getString(1));
            item.put("brand", plannedItem.getString(3));
            item.put("category", plannedItem.getString(4));
            item.put("unit", plannedItem.getString(5));
            item.put("unit_price_cents", plannedItem.getLong(2));
            item.put("quantity", 1);
            item.put("first_added_at", now);
            item.put("last_added_at", now);
            if (db.insertWithOnConflict("shopping_list_items", null, item,
                    SQLiteDatabase.CONFLICT_IGNORE) == -1) {
                db.execSQL("UPDATE shopping_list_items SET quantity = quantity + 1, " +
                                "unit_price_cents = ?, last_added_at = ?, scanned_code = ? " +
                                "WHERE list_id = ? AND shopping_item_id = ?",
                        new Object[]{plannedItem.getLong(2), now, barcode,
                                listId, shoppingItemId});
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            if (plannedItem != null) plannedItem.close();
            db.endTransaction();
        }
    }

    private Cursor findPlannedItem(SQLiteDatabase db, String barcode) {
        String fields = "SELECT s.id, s.name, " + EFFECTIVE_PRICE_SQL +
                ", s.brand, s.category, s.unit " +
                "FROM shopping_items s ";
        Cursor direct = db.rawQuery(fields +
                        "WHERE s.internal_code = ? AND s.active = 1 " +
                        "AND s.printable = 1 LIMIT 1",
                new String[]{barcode});
        if (direct.moveToFirst()) {
            direct.moveToPosition(-1);
            return direct;
        }
        direct.close();

        boolean isGtin = GtinValidator.isValid(barcode);
        return db.rawQuery(fields +
                        "JOIN shopping_item_products link ON link.shopping_item_id = s.id " +
                        "JOIN " + (isGtin ?
                        "product_gtins code ON code.product_id = link.product_id " :
                        "product_local_codes code ON code.product_id = link.product_id ") +
                        "WHERE " + (isGtin ? "code.gtin" : "code.code") +
                        " = ? AND s.active = 1 AND s.printable = 1 " +
                        "ORDER BY link.preference_order LIMIT 1",
                new String[]{barcode});
    }

    public void clearOpenList() {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            long listId = getOrCreateOpenListId(db, System.currentTimeMillis());
            db.delete("shopping_list_items", "list_id = ?", new String[]{String.valueOf(listId)});
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void removeLastUnit() {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor cursor = null;
        try {
            long listId = getOrCreateOpenListId(db, System.currentTimeMillis());
            cursor = db.rawQuery("SELECT id, quantity FROM shopping_list_items " +
                    "WHERE list_id = ? ORDER BY last_added_at DESC, id DESC LIMIT 1",
                    new String[]{String.valueOf(listId)});
            if (cursor.moveToFirst()) {
                long id = cursor.getLong(0);
                int quantity = cursor.getInt(1);
                if (quantity <= 1) {
                    db.delete("shopping_list_items", "id = ?", new String[]{String.valueOf(id)});
                } else {
                    db.execSQL("UPDATE shopping_list_items SET quantity = quantity - 1 " +
                            "WHERE id = ?", new Object[]{id});
                }
            }
            db.setTransactionSuccessful();
        } finally {
            if (cursor != null) cursor.close();
            db.endTransaction();
        }
    }

    public long finishOpenList() {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor total = null;
        try {
            long now = System.currentTimeMillis();
            long listId = getOrCreateOpenListId(db, now);
            total = db.rawQuery("SELECT COALESCE(SUM(i.quantity * " +
                            EFFECTIVE_PRICE_SQL + "), 0) " +
                    "FROM shopping_list_items i JOIN shopping_items s " +
                            "ON s.id = i.shopping_item_id WHERE i.list_id = ?",
                    new String[]{String.valueOf(listId)});
            total.moveToFirst();
            ContentValues closed = new ContentValues();
            closed.put("status", "CLOSED");
            closed.put("closed_at", now);
            closed.put("total_cents", total.getLong(0));
            db.update("shopping_lists", closed, "id = ?", new String[]{String.valueOf(listId)});
            createOpenList(db, now);
            db.setTransactionSuccessful();
            return listId;
        } finally {
            if (total != null) total.close();
            db.endTransaction();
        }
    }

    public List<CartItem> getOpenListItems() {
        SQLiteDatabase db = helper.getWritableDatabase();
        long listId = getOrCreateOpenListIdSafely(db);
        return readItems(db, listId, 0);
    }

    public DashboardSummary getDashboardSummary(int recentLimit) {
        SQLiteDatabase db = helper.getWritableDatabase();
        long listId = getOrCreateOpenListIdSafely(db);
        Cursor header = db.rawQuery("SELECT l.opened_at, l.store_name, " +
                        "COALESCE(SUM(i.quantity), 0), " +
                        "COALESCE(SUM(i.quantity * " + EFFECTIVE_PRICE_SQL + "), 0) " +
                        "FROM shopping_lists l LEFT JOIN shopping_list_items i " +
                        "ON i.list_id = l.id LEFT JOIN shopping_items s " +
                        "ON s.id = i.shopping_item_id " +
                        "WHERE l.id = ? GROUP BY l.id, l.opened_at, l.store_name",
                new String[]{String.valueOf(listId)});
        try {
            header.moveToFirst();
            return new DashboardSummary(listId, header.getLong(0), header.getString(1),
                    header.getInt(2), header.getLong(3),
                    readItems(db, listId, Math.max(1, Math.min(recentLimit, 50))));
        } finally {
            header.close();
        }
    }

    private List<CartItem> readItems(SQLiteDatabase db, long listId, int limit) {
        String limitSql = limit > 0 ? " LIMIT " + limit : "";
        Cursor cursor = db.rawQuery("SELECT i.scanned_code, i.item_name, i.quantity, " +
                        EFFECTIVE_PRICE_SQL + ", " +
                        "(SELECT link.product_id FROM shopping_item_products link " +
                        "WHERE link.shopping_item_id = i.shopping_item_id " +
                        "ORDER BY link.preference_order, link.product_id LIMIT 1), " +
                        "(SELECT p.image_path FROM shopping_item_products link " +
                        "JOIN products p ON p.id = link.product_id " +
                        "WHERE link.shopping_item_id = i.shopping_item_id " +
                        "ORDER BY link.preference_order, link.product_id LIMIT 1), " +
                        "i.last_added_at FROM shopping_list_items i " +
                        "JOIN shopping_items s ON s.id = i.shopping_item_id " +
                        "WHERE i.list_id = ? ORDER BY i.last_added_at DESC, i.id DESC" + limitSql,
                new String[]{String.valueOf(listId)});
        List<CartItem> items = new ArrayList<CartItem>();
        try {
            while (cursor.moveToNext()) {
                items.add(new CartItem(cursor.getString(0), cursor.getString(1), cursor.getInt(2),
                        cursor.getLong(3), cursor.isNull(4) ? null : cursor.getLong(4),
                        cursor.getString(5), cursor.getLong(6)));
            }
        } finally {
            cursor.close();
        }
        return items;
    }

    private long getOrCreateOpenListIdSafely(SQLiteDatabase db) {
        db.beginTransaction();
        try {
            long id = getOrCreateOpenListId(db, System.currentTimeMillis());
            db.setTransactionSuccessful();
            return id;
        } finally {
            db.endTransaction();
        }
    }

    private long getOrCreateOpenListId(SQLiteDatabase db, long now) {
        Cursor cursor = db.rawQuery("SELECT id FROM shopping_lists WHERE status = 'OPEN' LIMIT 1", null);
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : createOpenList(db, now);
        } finally {
            cursor.close();
        }
    }

    private long createOpenList(SQLiteDatabase db, long now) {
        ContentValues values = new ContentValues();
        values.put("status", "OPEN");
        values.put("opened_at", now);
        return db.insertOrThrow("shopping_lists", null, values);
    }
}
