package br.com.dragonboard.listacompras;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import java.util.ArrayList;
import java.util.List;

final class ShoppingDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "shopping.db";
    private static final int DB_VERSION = 1;

    ShoppingDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE products (barcode TEXT PRIMARY KEY, name TEXT NOT NULL, price_cents INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE cart (barcode TEXT PRIMARY KEY, quantity INTEGER NOT NULL DEFAULT 1, " +
                "FOREIGN KEY(barcode) REFERENCES products(barcode))");
        insertProduct(db, "7891000100103", "Arroz 5 kg", 2490);
        insertProduct(db, "7891910000197", "Feijão 1 kg", 899);
        insertProduct(db, "7894900011517", "Café 500 g", 1590);
    }

    private void insertProduct(SQLiteDatabase db, String barcode, String name, long cents) {
        ContentValues values = new ContentValues();
        values.put("barcode", barcode);
        values.put("name", name);
        values.put("price_cents", cents);
        db.insertOrThrow("products", null, values);
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // Migrações futuras devem preservar o carrinho e o catálogo locais.
    }

    boolean addOrIncrement(String barcode) {
        SQLiteDatabase db = getWritableDatabase();
        db.beginTransaction();
        Cursor product = null;
        try {
            product = db.rawQuery("SELECT 1 FROM products WHERE barcode = ?", new String[]{barcode});
            if (!product.moveToFirst()) return false;
            ContentValues initial = new ContentValues();
            initial.put("barcode", barcode);
            initial.put("quantity", 1);
            if (db.insertWithOnConflict("cart", null, initial, SQLiteDatabase.CONFLICT_IGNORE) == -1) {
                db.execSQL("UPDATE cart SET quantity = quantity + 1 WHERE barcode = ?", new Object[]{barcode});
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            if (product != null) product.close();
            db.endTransaction();
        }
    }

    void clearCart() {
        getWritableDatabase().delete("cart", null, null);
    }

    void removeLastUnit() {
        SQLiteDatabase db = getWritableDatabase();
        Cursor cursor = db.rawQuery("SELECT barcode, quantity FROM cart ORDER BY rowid DESC LIMIT 1", null);
        try {
            if (!cursor.moveToFirst()) return;
            String barcode = cursor.getString(0);
            int quantity = cursor.getInt(1);
            if (quantity <= 1) db.delete("cart", "barcode = ?", new String[]{barcode});
            else db.execSQL("UPDATE cart SET quantity = quantity - 1 WHERE barcode = ?", new Object[]{barcode});
        } finally {
            cursor.close();
        }
    }

    List<CartItem> getCart() {
        List<CartItem> items = new ArrayList<CartItem>();
        Cursor cursor = getReadableDatabase().rawQuery(
                "SELECT p.barcode, p.name, c.quantity, p.price_cents FROM cart c " +
                        "JOIN products p ON p.barcode = c.barcode ORDER BY c.rowid DESC", null);
        try {
            while (cursor.moveToNext()) {
                items.add(new CartItem(cursor.getString(0), cursor.getString(1),
                        cursor.getInt(2), cursor.getLong(3)));
            }
        } finally {
            cursor.close();
        }
        return items;
    }
}
