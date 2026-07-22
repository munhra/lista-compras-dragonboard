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
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.ArrayList;
import java.util.List;

final class ShoppingDb extends SQLiteOpenHelper {
    private static final String DB_NAME = "shopping.db";
    private static final int DB_VERSION = 5;
    private final Context appContext;

    ShoppingDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        appContext = context.getApplicationContext();
    }

    @Override public void onCreate(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE products (barcode TEXT PRIMARY KEY, name TEXT NOT NULL, " +
                "price_cents INTEGER NOT NULL, image_path TEXT, image_source TEXT, " +
                "image_source_url TEXT, image_updated_at TEXT)");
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

    private void upsertProduct(SQLiteDatabase db, String barcode, String name, long cents,
                               String imagePath, String imageSource, String imageSourceUrl,
                               String imageUpdatedAt) {
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("price_cents", cents);
        values.put("image_path", imagePath);
        values.put("image_source", imageSource);
        values.put("image_source_url", imageSourceUrl);
        values.put("image_updated_at", imageUpdatedAt);
        if (db.update("products", values, "barcode = ?", new String[]{barcode}) == 0) {
            values.put("barcode", barcode);
            db.insertOrThrow("products", null, values);
        }
    }

    private String copyProductImage(String assetPath) throws IOException {
        if (assetPath == null || assetPath.length() == 0) return null;
        if (!assetPath.startsWith("product_images/") || assetPath.contains("..")) {
            throw new IOException("Caminho de imagem inválido");
        }
        File directory = new File(appContext.getFilesDir(), "product_images");
        if (!directory.exists() && !directory.mkdirs()) {
            throw new IOException("Não foi possível criar o diretório de imagens");
        }
        File destination = new File(appContext.getFilesDir(), assetPath);
        InputStream input = null;
        FileOutputStream output = null;
        try {
            input = appContext.getAssets().open(assetPath);
            output = new FileOutputStream(destination, false);
            byte[] buffer = new byte[8192];
            int read;
            while ((read = input.read(buffer)) != -1) output.write(buffer, 0, read);
            return assetPath;
        } finally {
            if (output != null) try { output.close(); } catch (IOException ignored) { }
            if (input != null) try { input.close(); } catch (IOException ignored) { }
        }
    }

    private String nullableString(JSONObject object, String name) {
        return object.isNull(name) ? null : object.optString(name, null);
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
                String imagePath = copyProductImage(nullableString(product, "image_path"));
                upsertProduct(db, product.getString("barcode"),
                        product.getString("name"), product.optLong("price_cents", 0),
                        imagePath, nullableString(product, "image_source"),
                        nullableString(product, "image_source_url"),
                        nullableString(product, "image_updated_at"));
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
            String[] testCodes = {"7891000100103", "7894900011517"};
            for (String code : testCodes) {
                db.delete("cart", "barcode = ?", new String[]{code});
                db.delete("products", "barcode = ?", new String[]{code});
            }
        }
        if (oldVersion < 5) {
            db.execSQL("ALTER TABLE products ADD COLUMN image_path TEXT");
            db.execSQL("ALTER TABLE products ADD COLUMN image_source TEXT");
            db.execSQL("ALTER TABLE products ADD COLUMN image_source_url TEXT");
            db.execSQL("ALTER TABLE products ADD COLUMN image_updated_at TEXT");
            seedCatalog(db);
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
                "SELECT p.barcode, p.name, c.quantity, p.price_cents, p.image_path FROM cart c " +
                        "JOIN products p ON p.barcode = c.barcode ORDER BY c.rowid DESC", null);
        try {
            while (cursor.moveToNext()) {
                items.add(new CartItem(cursor.getString(0), cursor.getString(1),
                        cursor.getInt(2), cursor.getLong(3), cursor.getString(4)));
            }
        } finally {
            cursor.close();
        }
        return items;
    }
}
