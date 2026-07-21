package br.com.dragonboard.listacompras;

import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.database.sqlite.SQLiteOpenHelper;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

final class ShoppingDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "shopping.db";
    private static final int DB_VERSION = 3;
    private final Context appContext;

    ShoppingDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        appContext = context.getApplicationContext();
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE products (barcode TEXT PRIMARY KEY, name TEXT NOT NULL, price_cents INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE cart (barcode TEXT PRIMARY KEY, quantity INTEGER NOT NULL DEFAULT 1, " +
                "FOREIGN KEY(barcode) REFERENCES products(barcode))");
        seedCatalog(db);
    }

    private void insertProduct(SQLiteDatabase db, String barcode, String name, long cents) {
        ContentValues values = new ContentValues();
        values.put("barcode", barcode);
        values.put("name", name);
        values.put("price_cents", cents);
        db.insertOrThrow("products", null, values);
    }

    private void insertProductIfMissing(SQLiteDatabase db, String barcode, String name, long cents) {
        ContentValues values = new ContentValues();
        values.put("barcode", barcode);
        values.put("name", name);
        values.put("price_cents", cents);
        db.insertWithOnConflict("products", null, values, SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void insertInternalProducts(SQLiteDatabase db) {
        insertProductIfMissing(db, "INT:ALCATRA", "Alcatra Maturatta Friboi", 0);
        insertProductIfMissing(db, "INT:ALFACE", "Alface - 1 pé", 0);
        insertProductIfMissing(db, "INT:CEBOLA", "Cebola", 0);
        insertProductIfMissing(db, "INT:ALHO", "Alho", 0);
    }

    private void seedCatalog(SQLiteDatabase db) {
        InputStream stream = null;
        BufferedReader reader = null;
        try {
            stream = appContext.getAssets().open("catalog.json");
            reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) json.append(line);
            JSONArray products = new JSONArray(json.toString());
            for (int index = 0; index < products.length(); index++) {
                JSONObject product = products.getJSONObject(index);
                insertProductIfMissing(db, product.getString("barcode"),
                        product.getString("name"), product.optLong("price_cents", 0));
            }
        } catch (IOException error) {
            throw new IllegalStateException("Não foi possível ler o catálogo local", error);
        } catch (JSONException error) {
            throw new IllegalStateException("Catálogo local inválido", error);
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (IOException ignored) { }
            } else if (stream != null) {
                try { stream.close(); } catch (IOException ignored) { }
            }
        }
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        if (oldVersion < 2) {
            ContentValues sugar = new ContentValues();
            sugar.put("name", "Açúcar refinado União 1 kg");
            sugar.put("price_cents", 0);
            db.update("products", sugar, "barcode = ?", new String[]{"7891910000197"});
            insertInternalProducts(db);
        }
        if (oldVersion < 3) {
            seedCatalog(db);
            String[] testCodes = {"7891000100103", "7894900011517"};
            for (String code : testCodes) {
                db.delete("cart", "barcode = ?", new String[]{code});
                db.delete("products", "barcode = ?", new String[]{code});
            }
        }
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
