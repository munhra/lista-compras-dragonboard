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

public final class ShoppingDb extends SQLiteOpenHelper {
    public static final String DB_NAME = "shopping.db";
    public static final int DB_VERSION = 16;
    private final Context appContext;

    public ShoppingDb(Context context) {
        super(context, DB_NAME, null, DB_VERSION);
        appContext = context.getApplicationContext();
    }

    @Override public void onConfigure(SQLiteDatabase db) {
        super.onConfigure(db);
        db.setForeignKeyConstraintsEnabled(true);
    }

    @Override public void onCreate(SQLiteDatabase db) {
        createCurrentSchema(db);
        seedCatalog(db);
        createOpenList(db, System.currentTimeMillis());
    }

    @Override public void onUpgrade(SQLiteDatabase db, int oldVersion, int newVersion) {
        // SQLiteOpenHelper normalmente ja abre a transacao. O caminho alternativo
        // tambem garante atomicidade caso onUpgrade seja chamado diretamente em teste.
        boolean ownsTransaction = !db.inTransaction();
        if (ownsTransaction) db.beginTransaction();
        try {
            if (oldVersion < 2) {
                ContentValues sugar = new ContentValues();
                sugar.put("name", "Açúcar refinado União 1 kg");
                sugar.put("price_cents", 0);
                db.update("products", sugar, "barcode = ?", new String[]{"7891910000197"});
                insertInternalProductsLegacy(db);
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
            }
            if (oldVersion < 6) {
                migrateToVersion6(db);
                if (oldVersion < 5) seedCatalogLegacy(db);
            }
            if (oldVersion < 7) {
                migrateToVersion7(db);
            }
            if (oldVersion < 8) {
                migrateToVersion8(db);
            }
            if (oldVersion < 9) {
                migrateToVersion9(db);
            }
            if (oldVersion < 10) {
                migrateToVersion10(db);
            }
            if (oldVersion < 11) {
                migrateToVersion11(db);
            }
            if (oldVersion < 12) {
                migrateToVersion12(db);
            }
            if (oldVersion < 13) {
                migrateToVersion13(db);
            }
            if (oldVersion < 14) {
                migrateToVersion14(db);
            }
            if (oldVersion < 15) {
                migrateToVersion15(db);
            }
            if (oldVersion < 16) {
                migrateToVersion16(db);
            }
            if (ownsTransaction) db.setTransactionSuccessful();
        } finally {
            if (ownsTransaction) db.endTransaction();
        }
    }

    private void createCurrentSchema(SQLiteDatabase db) {
        createProductsTable(db);
        createProductImagesTable(db);
        createProductCodeTables(db);
        createShoppingItemTables(db);
        createShoppingListTables(db);
        createPurchaseTables(db);
        createProductCreationOriginsTable(db);
    }

    private void createProductsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE products (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "name TEXT NOT NULL, price_cents INTEGER NOT NULL DEFAULT 0, brand TEXT, " +
                "category TEXT, unit TEXT NOT NULL DEFAULT 'UN', created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL, image_path TEXT, image_source TEXT, " +
                "image_source_url TEXT, image_updated_at TEXT)");
        db.execSQL("CREATE INDEX idx_products_name ON products(name COLLATE NOCASE)");
    }

    private void createProductImagesTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE product_images (" +
                "product_id INTEGER PRIMARY KEY, mime_type TEXT NOT NULL, " +
                "image_data BLOB NOT NULL, width INTEGER NOT NULL CHECK(width > 0), " +
                "height INTEGER NOT NULL CHECK(height > 0), created_at INTEGER NOT NULL, " +
                "FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE)");
    }

    private void createProductCodeTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE product_gtins (gtin TEXT PRIMARY KEY, product_id INTEGER NOT NULL, " +
                "is_primary INTEGER NOT NULL DEFAULT 0 CHECK(is_primary IN (0, 1)), " +
                "created_at INTEGER NOT NULL, FOREIGN KEY(product_id) REFERENCES products(id) " +
                "ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX idx_product_gtins_product ON product_gtins(product_id)");
        db.execSQL("CREATE UNIQUE INDEX idx_product_gtins_one_primary " +
                "ON product_gtins(product_id) WHERE is_primary = 1");
        db.execSQL("CREATE TABLE product_local_codes (code TEXT PRIMARY KEY, " +
                "product_id INTEGER NOT NULL, created_at INTEGER NOT NULL, " +
                "FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX idx_product_local_codes_product " +
                "ON product_local_codes(product_id)");
        db.execSQL("CREATE TABLE merchants (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "cnpj TEXT NOT NULL UNIQUE CHECK(length(cnpj) = 14), name TEXT, " +
                "created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)");
        db.execSQL("CREATE TABLE merchant_product_codes (merchant_id INTEGER NOT NULL, " +
                "merchant_code TEXT NOT NULL, product_id INTEGER NOT NULL, " +
                "confirmed_at INTEGER NOT NULL, PRIMARY KEY(merchant_id, merchant_code), " +
                "FOREIGN KEY(merchant_id) REFERENCES merchants(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX idx_merchant_product_codes_product " +
                "ON merchant_product_codes(product_id)");
    }

    private void createShoppingListTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE shopping_lists (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "status TEXT NOT NULL CHECK(status IN ('OPEN', 'CLOSED')), store_name TEXT, " +
                "opened_at INTEGER NOT NULL, closed_at INTEGER, total_cents INTEGER)");
        db.execSQL("CREATE UNIQUE INDEX idx_shopping_lists_single_open ON shopping_lists(status) " +
                "WHERE status = 'OPEN'");
        db.execSQL("CREATE INDEX idx_shopping_lists_closed_at ON shopping_lists(closed_at)");
        createShoppingListItemsTable(db);
        createShoppingListItemIndexes(db);
    }

    private void createShoppingListItemsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE shopping_list_items (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "list_id INTEGER NOT NULL, shopping_item_id INTEGER NOT NULL, " +
                "scanned_code TEXT NOT NULL, item_name TEXT NOT NULL, brand TEXT, category TEXT, " +
                "unit TEXT NOT NULL, " +
                "unit_price_cents INTEGER NOT NULL, quantity INTEGER NOT NULL CHECK(quantity > 0), " +
                "first_added_at INTEGER NOT NULL, last_added_at INTEGER NOT NULL, " +
                "UNIQUE(list_id, shopping_item_id), " +
                "FOREIGN KEY(list_id) REFERENCES shopping_lists(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(shopping_item_id) REFERENCES shopping_items(id))");
    }

    private void createShoppingListItemIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX idx_shopping_list_items_list_recent " +
                "ON shopping_list_items(list_id, last_added_at DESC)");
        db.execSQL("CREATE INDEX idx_shopping_list_items_planned " +
                "ON shopping_list_items(shopping_item_id)");
    }

    private void createShoppingItemTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE shopping_items (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, internal_code TEXT NOT NULL UNIQUE, " +
                "name TEXT NOT NULL, price_cents INTEGER NOT NULL DEFAULT 0, brand TEXT, " +
                "category TEXT, unit TEXT NOT NULL DEFAULT 'UN', " +
                "display_order INTEGER NOT NULL, active INTEGER NOT NULL DEFAULT 1 " +
                "CHECK(active IN (0, 1)), printable INTEGER NOT NULL DEFAULT 1 " +
                "CHECK(printable IN (0, 1)), created_at INTEGER NOT NULL, " +
                "updated_at INTEGER NOT NULL, manual_price_cents INTEGER " +
                "CHECK(manual_price_cents IS NULL OR manual_price_cents >= 0))");
        db.execSQL("CREATE INDEX idx_shopping_items_display " +
                "ON shopping_items(active DESC, display_order, name COLLATE NOCASE)");
        db.execSQL("CREATE TABLE shopping_item_products (" +
                "shopping_item_id INTEGER NOT NULL, product_id INTEGER NOT NULL UNIQUE, " +
                "preference_order INTEGER NOT NULL DEFAULT 0, linked_at INTEGER NOT NULL, " +
                "PRIMARY KEY(shopping_item_id, product_id), " +
                "FOREIGN KEY(shopping_item_id) REFERENCES shopping_items(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX idx_shopping_item_products_item " +
                "ON shopping_item_products(shopping_item_id, preference_order)");
    }

    private void createPurchaseTables(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE purchases (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "access_key TEXT NOT NULL UNIQUE, merchant_id INTEGER NOT NULL, " +
                "issued_at INTEGER, total_cents INTEGER, discount_cents INTEGER NOT NULL DEFAULT 0, " +
                "created_at INTEGER NOT NULL, archived_at INTEGER, " +
                "FOREIGN KEY(merchant_id) REFERENCES merchants(id))");
        db.execSQL("CREATE INDEX idx_purchases_issued_at ON purchases(issued_at DESC)");
        db.execSQL("CREATE INDEX idx_purchases_merchant ON purchases(merchant_id)");
        db.execSQL("CREATE INDEX idx_purchases_archived_at ON purchases(archived_at)");
        db.execSQL("CREATE TABLE purchase_items (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "purchase_id INTEGER NOT NULL, product_id INTEGER, merchant_code TEXT, " +
                "reported_gtin TEXT, receipt_description TEXT NOT NULL, " +
                "quantity NUMERIC NOT NULL CHECK(quantity > 0), unit TEXT NOT NULL, " +
                "unit_price_cents INTEGER NOT NULL CHECK(unit_price_cents >= 0), " +
                "discount_cents INTEGER NOT NULL DEFAULT 0 CHECK(discount_cents >= 0), " +
                "total_cents INTEGER NOT NULL CHECK(total_cents >= 0), " +
                "FOREIGN KEY(purchase_id) REFERENCES purchases(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE SET NULL)");
        db.execSQL("CREATE INDEX idx_purchase_items_purchase ON purchase_items(purchase_id)");
        db.execSQL("CREATE INDEX idx_purchase_items_product ON purchase_items(product_id)");
    }

    private void createProductCreationOriginsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE IF NOT EXISTS product_creation_origins (" +
                "product_id INTEGER PRIMARY KEY, purchase_item_id INTEGER NOT NULL UNIQUE, " +
                "created_at INTEGER NOT NULL, " +
                "FOREIGN KEY(product_id) REFERENCES products(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(purchase_item_id) REFERENCES purchase_items(id) ON DELETE CASCADE)");
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_product_creation_origins_item " +
                "ON product_creation_origins(purchase_item_id)");
    }

    private void migrateToVersion8(SQLiteDatabase db) {
        if (!hasColumn(db, "purchases", "discount_cents")) {
            db.execSQL("ALTER TABLE purchases ADD COLUMN discount_cents " +
                    "INTEGER NOT NULL DEFAULT 0");
        }
    }

    private void migrateToVersion9(SQLiteDatabase db) {
        long listItemCount = queryCount(db, "shopping_list_items");
        createShoppingItemTables(db);
        seedShoppingItemsFromCatalog(db);
        createLegacyShoppingItemsForList(db);

        db.execSQL("DROP INDEX IF EXISTS idx_shopping_list_items_list_recent");
        db.execSQL("DROP INDEX IF EXISTS idx_shopping_list_items_product");
        db.execSQL("ALTER TABLE shopping_list_items RENAME TO shopping_list_items_v8");
        createShoppingListItemsTable(db);
        db.execSQL("INSERT INTO shopping_list_items " +
                        "(id, list_id, shopping_item_id, scanned_code, item_name, brand, category, " +
                        "unit, unit_price_cents, quantity, first_added_at, last_added_at) " +
                        "SELECT old.id, old.list_id, link.shopping_item_id, old.scanned_code, " +
                        "old.product_name, old.brand, old.category, old.unit, " +
                        "old.unit_price_cents, old.quantity, old.first_added_at, old.last_added_at " +
                        "FROM shopping_list_items_v8 old " +
                        "JOIN shopping_item_products link ON link.product_id = old.product_id");
        db.execSQL("DROP TABLE shopping_list_items_v8");
        createShoppingListItemIndexes(db);
        if (queryCount(db, "shopping_list_items") != listItemCount) {
            throw new IllegalStateException(
                    "Migração cancelada: itens planejados não foram preservados");
        }
        assertForeignKeyIntegrity(db);
    }

    private void migrateToVersion10(SQLiteDatabase db) {
        if (!hasColumn(db, "product_gtins", "is_primary")) {
            db.execSQL("ALTER TABLE product_gtins ADD COLUMN is_primary " +
                    "INTEGER NOT NULL DEFAULT 0 CHECK(is_primary IN (0, 1))");
        }
        db.execSQL("UPDATE product_gtins SET is_primary = 1 " +
                "WHERE gtin = (SELECT MIN(first.gtin) FROM product_gtins first " +
                "WHERE first.product_id = product_gtins.product_id)");
        db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS idx_product_gtins_one_primary " +
                "ON product_gtins(product_id) WHERE is_primary = 1");
    }

    private void migrateToVersion11(SQLiteDatabase db) {
        if (!hasColumn(db, "purchases", "archived_at")) {
            db.execSQL("ALTER TABLE purchases ADD COLUMN archived_at INTEGER");
        }
        db.execSQL("CREATE INDEX IF NOT EXISTS idx_purchases_archived_at " +
                "ON purchases(archived_at)");
    }

    private void migrateToVersion12(SQLiteDatabase db) {
        createProductImagesTable(db);
    }

    private void migrateToVersion13(SQLiteDatabase db) {
        if (!hasColumn(db, "shopping_items", "printable")) {
            db.execSQL("ALTER TABLE shopping_items ADD COLUMN printable " +
                    "INTEGER NOT NULL DEFAULT 1 CHECK(printable IN (0, 1))");
        }
        db.execSQL("UPDATE products SET category = (" +
                "SELECT category_item.name FROM shopping_item_products category_link " +
                "JOIN shopping_items category_item " +
                "ON category_item.id = category_link.shopping_item_id " +
                "WHERE category_link.product_id = products.id LIMIT 1) " +
                "WHERE EXISTS (SELECT 1 FROM shopping_item_products category_link " +
                "WHERE category_link.product_id = products.id)");
        assertForeignKeyIntegrity(db);
    }

    private void migrateToVersion14(SQLiteDatabase db) {
        createProductCreationOriginsTable(db);
        assertForeignKeyIntegrity(db);
    }

    private void migrateToVersion15(SQLiteDatabase db) {
        normalizeDefaultUnits(db, "products");
        normalizeDefaultUnits(db, "shopping_items");
        assertForeignKeyIntegrity(db);
    }

    private void migrateToVersion16(SQLiteDatabase db) {
        if (!hasColumn(db, "shopping_items", "manual_price_cents")) {
            db.execSQL("ALTER TABLE shopping_items ADD COLUMN manual_price_cents " +
                    "INTEGER CHECK(manual_price_cents IS NULL OR manual_price_cents >= 0)");
        }
        assertForeignKeyIntegrity(db);
    }

    private void normalizeDefaultUnits(SQLiteDatabase db, String table) {
        db.execSQL("UPDATE " + table + " SET unit = CASE " +
                "WHEN unit IS NULL OR length(trim(unit)) = 0 THEN 'UN' " +
                "WHEN upper(trim(unit)) = 'UN0001' THEN 'UN' " +
                "WHEN upper(trim(unit)) = 'KG0001' THEN 'KG' " +
                "ELSE upper(trim(unit)) END");
    }

    private void createLegacyShoppingItemsForList(SQLiteDatabase db) {
        Cursor cursor = db.rawQuery(
                "SELECT DISTINCT p.id, p.name, p.price_cents, p.brand, p.category, p.unit " +
                        "FROM shopping_list_items i JOIN products p ON p.id = i.product_id " +
                        "LEFT JOIN shopping_item_products link ON link.product_id = p.id " +
                        "WHERE link.product_id IS NULL ORDER BY p.id", null);
        try {
            while (cursor.moveToNext()) {
                long productId = cursor.getLong(0);
                long itemId = insertShoppingItem(db, "LEGACY:" + productId,
                        cursor.getString(1), cursor.getLong(2), cursor.getString(3),
                        cursor.getString(4), cursor.getString(5),
                        1000 + (int) Math.min(productId, Integer.MAX_VALUE - 1000), false);
                insertShoppingItemProduct(db, itemId, productId, 1);
            }
        } finally {
            cursor.close();
        }
    }

    private boolean hasColumn(SQLiteDatabase db, String table, String column) {
        Cursor cursor = db.rawQuery("PRAGMA table_info(" + table + ")", null);
        try {
            while (cursor.moveToNext()) {
                if (column.equals(cursor.getString(1))) return true;
            }
            return false;
        } finally {
            cursor.close();
        }
    }

    private void migrateToVersion7(SQLiteDatabase db) {
        long productCount = queryCount(db, "products");
        long listItemCount = queryCount(db, "shopping_list_items");
        db.execSQL("DROP INDEX IF EXISTS idx_shopping_list_items_list_recent");
        db.execSQL("DROP INDEX IF EXISTS idx_shopping_list_items_barcode");
        db.execSQL("ALTER TABLE shopping_list_items RENAME TO shopping_list_items_legacy");
        db.execSQL("ALTER TABLE products RENAME TO products_legacy");

        createProductsTable(db);
        createProductCodeTables(db);
        migrateLegacyProducts(db);

        createVersion7ShoppingListItemsTable(db);
        db.execSQL("INSERT INTO shopping_list_items " +
                        "(id, list_id, product_id, scanned_code, product_name, brand, category, " +
                        "unit, unit_price_cents, quantity, first_added_at, last_added_at) " +
                        "SELECT i.id, i.list_id, p.rowid, i.barcode, i.product_name, i.brand, " +
                        "i.category, i.unit, i.unit_price_cents, i.quantity, i.first_added_at, " +
                        "i.last_added_at FROM shopping_list_items_legacy i " +
                        "JOIN products_legacy p ON p.barcode = i.barcode");
        db.execSQL("DROP TABLE shopping_list_items_legacy");
        db.execSQL("DROP TABLE products_legacy");
        createVersion7ShoppingListItemIndexes(db);
        createPurchaseTables(db);
        if (queryCount(db, "products") != productCount ||
                queryCount(db, "shopping_list_items") != listItemCount) {
            throw new IllegalStateException("Migração cancelada: contagem de dados divergente");
        }
        assertForeignKeyIntegrity(db);
    }

    private void createVersion7ShoppingListItemsTable(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE shopping_list_items (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "list_id INTEGER NOT NULL, product_id INTEGER NOT NULL, scanned_code TEXT NOT NULL, " +
                "product_name TEXT NOT NULL, brand TEXT, category TEXT, unit TEXT NOT NULL, " +
                "unit_price_cents INTEGER NOT NULL, quantity INTEGER NOT NULL CHECK(quantity > 0), " +
                "first_added_at INTEGER NOT NULL, last_added_at INTEGER NOT NULL, " +
                "UNIQUE(list_id, product_id), " +
                "FOREIGN KEY(list_id) REFERENCES shopping_lists(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(product_id) REFERENCES products(id))");
    }

    private void createVersion7ShoppingListItemIndexes(SQLiteDatabase db) {
        db.execSQL("CREATE INDEX idx_shopping_list_items_list_recent " +
                "ON shopping_list_items(list_id, last_added_at DESC)");
        db.execSQL("CREATE INDEX idx_shopping_list_items_product " +
                "ON shopping_list_items(product_id)");
    }

    private long queryCount(SQLiteDatabase db, String table) {
        Cursor cursor = db.rawQuery("SELECT COUNT(*) FROM " + table, null);
        try {
            cursor.moveToFirst();
            return cursor.getLong(0);
        } finally {
            cursor.close();
        }
    }

    private void assertForeignKeyIntegrity(SQLiteDatabase db) {
        Cursor cursor = db.rawQuery("PRAGMA foreign_key_check", null);
        try {
            if (cursor.moveToFirst()) {
                throw new IllegalStateException("Migração cancelada: referência inválida");
            }
        } finally {
            cursor.close();
        }
    }

    private void migrateLegacyProducts(SQLiteDatabase db) {
        Cursor cursor = db.rawQuery("SELECT rowid, barcode, name, price_cents, brand, category, " +
                "unit, created_at, updated_at, image_path, image_source, image_source_url, " +
                "image_updated_at FROM products_legacy ORDER BY rowid", null);
        try {
            while (cursor.moveToNext()) {
                long productId = cursor.getLong(0);
                String code = cursor.getString(1);
                ContentValues product = new ContentValues();
                product.put("id", productId);
                product.put("name", cursor.getString(2));
                product.put("price_cents", cursor.getLong(3));
                product.put("brand", cursor.getString(4));
                product.put("category", cursor.getString(5));
                product.put("unit", cursor.getString(6));
                product.put("created_at", cursor.getLong(7));
                product.put("updated_at", cursor.getLong(8));
                product.put("image_path", cursor.getString(9));
                product.put("image_source", cursor.getString(10));
                product.put("image_source_url", cursor.getString(11));
                product.put("image_updated_at", cursor.getString(12));
                db.insertOrThrow("products", null, product);
                insertProductCode(db, productId, code, cursor.getLong(7));
            }
        } finally {
            cursor.close();
        }
    }

    private void migrateToVersion6(SQLiteDatabase db) {
        long now = System.currentTimeMillis();
        db.execSQL("ALTER TABLE products ADD COLUMN brand TEXT");
        db.execSQL("ALTER TABLE products ADD COLUMN category TEXT");
        db.execSQL("ALTER TABLE products ADD COLUMN unit TEXT NOT NULL DEFAULT 'un'");
        db.execSQL("ALTER TABLE products ADD COLUMN created_at INTEGER NOT NULL DEFAULT 0");
        db.execSQL("ALTER TABLE products ADD COLUMN updated_at INTEGER NOT NULL DEFAULT 0");
        db.execSQL("UPDATE products SET created_at = ?, updated_at = ? " +
                "WHERE created_at = 0 OR updated_at = 0", new Object[]{now, now});
        createShoppingListTablesVersion6(db);
        long listId = createOpenList(db, now);
        db.execSQL("INSERT INTO shopping_list_items " +
                        "(list_id, barcode, product_name, brand, category, unit, unit_price_cents, " +
                        "quantity, first_added_at, last_added_at) " +
                        "SELECT ?, p.barcode, p.name, p.brand, p.category, p.unit, p.price_cents, " +
                        "c.quantity, ?, ? FROM cart c JOIN products p ON p.barcode = c.barcode",
                new Object[]{listId, now, now});
        db.execSQL("DROP TABLE cart");
    }

    private void createShoppingListTablesVersion6(SQLiteDatabase db) {
        db.execSQL("CREATE TABLE shopping_lists (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "status TEXT NOT NULL CHECK(status IN ('OPEN', 'CLOSED')), store_name TEXT, " +
                "opened_at INTEGER NOT NULL, closed_at INTEGER, total_cents INTEGER)");
        db.execSQL("CREATE UNIQUE INDEX idx_shopping_lists_single_open ON shopping_lists(status) " +
                "WHERE status = 'OPEN'");
        db.execSQL("CREATE INDEX idx_shopping_lists_closed_at ON shopping_lists(closed_at)");
        db.execSQL("CREATE TABLE shopping_list_items (id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "list_id INTEGER NOT NULL, barcode TEXT NOT NULL, product_name TEXT NOT NULL, " +
                "brand TEXT, category TEXT, unit TEXT NOT NULL, unit_price_cents INTEGER NOT NULL, " +
                "quantity INTEGER NOT NULL CHECK(quantity > 0), first_added_at INTEGER NOT NULL, " +
                "last_added_at INTEGER NOT NULL, UNIQUE(list_id, barcode), " +
                "FOREIGN KEY(list_id) REFERENCES shopping_lists(id) ON DELETE CASCADE, " +
                "FOREIGN KEY(barcode) REFERENCES products(barcode))");
        db.execSQL("CREATE INDEX idx_shopping_list_items_list_recent " +
                "ON shopping_list_items(list_id, last_added_at DESC)");
        db.execSQL("CREATE INDEX idx_shopping_list_items_barcode ON shopping_list_items(barcode)");
    }

    private long createOpenList(SQLiteDatabase db, long openedAt) {
        ContentValues values = new ContentValues();
        values.put("status", "OPEN");
        values.put("opened_at", openedAt);
        return db.insertOrThrow("shopping_lists", null, values);
    }

    private void insertProductCode(SQLiteDatabase db, long productId, String code, long createdAt) {
        boolean isGtin = GtinValidator.isValid(code);
        ContentValues values = new ContentValues();
        values.put(isGtin ? "gtin" : "code", code.trim());
        values.put("product_id", productId);
        if (isGtin) values.put("is_primary", 1);
        values.put("created_at", createdAt);
        db.insertOrThrow(isGtin ? "product_gtins" : "product_local_codes", null, values);
    }

    private void upsertProduct(SQLiteDatabase db, String code, String name, long cents,
                               String imagePath, String imageSource, String imageSourceUrl,
                               String imageUpdatedAt) {
        long now = System.currentTimeMillis();
        Long productId = findProductIdByCode(db, code);
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("price_cents", cents);
        values.put("image_path", imagePath);
        values.put("image_source", imageSource);
        values.put("image_source_url", imageSourceUrl);
        values.put("image_updated_at", imageUpdatedAt);
        values.put("updated_at", now);
        if (productId == null) {
            values.put("unit", UnitNormalizer.DEFAULT_UNIT);
            values.put("created_at", now);
            productId = db.insertOrThrow("products", null, values);
            insertProductCode(db, productId, code, now);
        } else {
            db.update("products", values, "id = ?",
                    new String[]{String.valueOf(productId)});
        }
    }

    private Long findProductIdByCode(SQLiteDatabase db, String code) {
        boolean gtin = GtinValidator.isValid(code);
        Cursor cursor = db.rawQuery("SELECT product_id FROM " +
                        (gtin ? "product_gtins WHERE gtin = ?" :
                                "product_local_codes WHERE code = ?"),
                new String[]{code.trim()});
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : null;
        } finally {
            cursor.close();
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

    private void seedCatalog(SQLiteDatabase db) {
        readCatalog(db, false);
    }

    private void seedCatalogLegacy(SQLiteDatabase db) {
        readCatalog(db, true);
    }

    private void readCatalog(SQLiteDatabase db, boolean legacySchema) {
        try {
            JSONArray products = readCatalogAsset();
            for (int index = 0; index < products.length(); index++) {
                JSONObject product = products.getJSONObject(index);
                String imagePath = copyProductImage(nullableString(product, "image_path"));
                if (legacySchema) {
                    upsertProductLegacy(db, product.getString("barcode"),
                            product.getString("name"), product.optLong("price_cents", 0),
                            imagePath, nullableString(product, "image_source"),
                            nullableString(product, "image_source_url"),
                            nullableString(product, "image_updated_at"));
                } else {
                    String barcode = product.getString("barcode");
                    upsertProduct(db, barcode,
                            product.getString("name"), product.optLong("price_cents", 0),
                            imagePath, nullableString(product, "image_source"),
                            nullableString(product, "image_source_url"),
                            nullableString(product, "image_updated_at"));
                    Long productId = findProductIdByCode(db, barcode);
                    if (productId == null) {
                        throw new IllegalStateException("Produto do catálogo não encontrado");
                    }
                    upsertShoppingItemFromCatalog(db, product, productId);
                }
            }
        } catch (IOException error) {
            throw new IllegalStateException("Não foi possível ler o catálogo local", error);
        } catch (JSONException error) {
            throw new IllegalStateException("Catálogo local inválido", error);
        }
    }

    private void seedShoppingItemsFromCatalog(SQLiteDatabase db) {
        try {
            JSONArray products = readCatalogAsset();
            for (int index = 0; index < products.length(); index++) {
                JSONObject product = products.getJSONObject(index);
                Long productId = findProductIdByCode(db, product.getString("barcode"));
                if (productId != null) upsertShoppingItemFromCatalog(db, product, productId);
            }
        } catch (IOException error) {
            throw new IllegalStateException("Não foi possível ler o catálogo local", error);
        } catch (JSONException error) {
            throw new IllegalStateException("Catálogo local inválido", error);
        }
    }

    private JSONArray readCatalogAsset() throws IOException, JSONException {
        InputStream stream = null;
        BufferedReader reader = null;
        try {
            stream = appContext.getAssets().open("catalog.json");
            reader = new BufferedReader(new InputStreamReader(stream, "UTF-8"));
            StringBuilder json = new StringBuilder();
            String line;
            while ((line = reader.readLine()) != null) json.append(line);
            return new JSONArray(json.toString());
        } finally {
            if (reader != null) {
                try { reader.close(); } catch (IOException ignored) { }
            } else if (stream != null) {
                try { stream.close(); } catch (IOException ignored) { }
            }
        }
    }

    private void upsertShoppingItemFromCatalog(SQLiteDatabase db, JSONObject product,
                                               long productId) throws JSONException {
        int rank = product.getInt("rank");
        String internalCode = product.optString(
                "shopping_code", ShoppingItemCode.forPosition(rank));
        if (!ShoppingItemCode.isValid(internalCode)) {
            throw new JSONException("Código de categoria imprimível inválido");
        }
        String name = product.optString("shopping_name", product.getString("name"));
        Long itemId = findShoppingItemIdByCode(db, internalCode);
        if (itemId == null) {
            itemId = insertShoppingItem(db, internalCode, name,
                    product.optLong("price_cents", 0),
                    nullableString(product, "brand"), nullableString(product, "category"),
                    UnitNormalizer.normalize(product.optString(
                            "unit", UnitNormalizer.DEFAULT_UNIT)), rank, true);
        }
        insertShoppingItemProduct(db, itemId, productId, 1);
    }

    private Long findShoppingItemIdByCode(SQLiteDatabase db, String internalCode) {
        Cursor cursor = db.rawQuery(
                "SELECT id FROM shopping_items WHERE internal_code = ?",
                new String[]{internalCode});
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : null;
        } finally {
            cursor.close();
        }
    }

    private long insertShoppingItem(SQLiteDatabase db, String internalCode, String name,
                                    long priceCents, String brand, String category, String unit,
                                    int displayOrder, boolean active) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put("internal_code", internalCode);
        values.put("name", name);
        values.put("price_cents", priceCents);
        values.put("brand", brand);
        values.put("category", category);
        values.put("unit", UnitNormalizer.normalize(unit));
        values.put("display_order", displayOrder);
        values.put("active", active ? 1 : 0);
        values.put("printable", 1);
        values.put("created_at", now);
        values.put("updated_at", now);
        return db.insertOrThrow("shopping_items", null, values);
    }

    private void insertShoppingItemProduct(SQLiteDatabase db, long itemId, long productId,
                                           int preferenceOrder) {
        ContentValues values = new ContentValues();
        values.put("shopping_item_id", itemId);
        values.put("product_id", productId);
        values.put("preference_order", preferenceOrder);
        values.put("linked_at", System.currentTimeMillis());
        db.insertWithOnConflict("shopping_item_products", null, values,
                SQLiteDatabase.CONFLICT_IGNORE);
    }

    private void upsertProductLegacy(SQLiteDatabase db, String barcode, String name, long cents,
                                     String imagePath, String imageSource, String imageSourceUrl,
                                     String imageUpdatedAt) {
        long now = System.currentTimeMillis();
        ContentValues values = new ContentValues();
        values.put("name", name);
        values.put("price_cents", cents);
        values.put("image_path", imagePath);
        values.put("image_source", imageSource);
        values.put("image_source_url", imageSourceUrl);
        values.put("image_updated_at", imageUpdatedAt);
        values.put("updated_at", now);
        if (db.update("products", values, "barcode = ?", new String[]{barcode}) == 0) {
            values.put("barcode", barcode);
            values.put("unit", "un");
            values.put("created_at", now);
            db.insertOrThrow("products", null, values);
        }
    }

    private void insertInternalProductsLegacy(SQLiteDatabase db) {
        insertLegacyProductIfMissing(db, "INT:ALCATRA", "Alcatra Maturatta Friboi");
        insertLegacyProductIfMissing(db, "INT:ALFACE", "Alface - 1 pé");
        insertLegacyProductIfMissing(db, "INT:CEBOLA", "Cebola");
        insertLegacyProductIfMissing(db, "INT:ALHO", "Alho");
    }

    private void insertLegacyProductIfMissing(SQLiteDatabase db, String barcode, String name) {
        ContentValues values = new ContentValues();
        values.put("barcode", barcode);
        values.put("name", name);
        values.put("price_cents", 0);
        db.insertWithOnConflict("products", null, values, SQLiteDatabase.CONFLICT_IGNORE);
    }
}
