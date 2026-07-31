package br.com.dragonboard.listacompras.repository;

import android.content.ContentValues;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;

import br.com.dragonboard.listacompras.GtinValidator;
import br.com.dragonboard.listacompras.MerchantCodeAssociation;
import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ProductCatalogItem;
import br.com.dragonboard.listacompras.ProductDeletionImpact;
import br.com.dragonboard.listacompras.ProductDetails;
import br.com.dragonboard.listacompras.ProductImageData;
import br.com.dragonboard.listacompras.ProductPurchaseOccurrence;
import br.com.dragonboard.listacompras.ProductSourceReleaseResult;
import br.com.dragonboard.listacompras.UnitNormalizer;
import br.com.dragonboard.listacompras.PurchaseSnapshotIntegrity;
import br.com.dragonboard.listacompras.ShoppingDb;

import java.util.ArrayList;
import java.util.List;

public final class ProductRepository {
    private static final String PRODUCT_SELECT =
            "SELECT p.id, COALESCE(" +
                    "(SELECT g.gtin FROM product_gtins g WHERE g.product_id = p.id " +
                    "ORDER BY g.is_primary DESC, g.gtin LIMIT 1), " +
                    "(SELECT l.code FROM product_local_codes l WHERE l.product_id = p.id " +
                    "ORDER BY l.code LIMIT 1)), " +
                    "p.name, p.price_cents, p.brand, p.category, p.unit FROM products p ";

    private final ShoppingDb helper;

    public ProductRepository(ShoppingDb helper) {
        this.helper = helper;
    }

    /**
     * Compatibilidade com as telas existentes: resolve GTIN ou codigo local do aplicativo.
     * Codigos internos de supermercado nunca sao resolvidos sem o CNPJ do estabelecimento.
     */
    public Product findByBarcode(String code) {
        if (code == null) return null;
        return GtinValidator.isValid(code) ? findByGtin(code) : findByLocalCode(code.trim());
    }

    public Product findById(long productId) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                PRODUCT_SELECT + "WHERE p.id = ?", new String[]{String.valueOf(productId)});
        try {
            return cursor.moveToFirst() ? readProduct(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    public List<ProductCatalogItem> listCatalog(String query, String filter,
                                                int limit, int offset) {
        List<String> arguments = new ArrayList<String>();
        String where = catalogWhere(query, filter, arguments);
        arguments.add(String.valueOf(limit));
        arguments.add(String.valueOf(offset));
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT p.id, p.name, p.price_cents, p.brand, p.category, " +
                        "(SELECT category_link.shopping_item_id " +
                        "FROM shopping_item_products category_link " +
                        "WHERE category_link.product_id = p.id LIMIT 1), p.unit, " +
                        "CASE WHEN p.image_path IS NOT NULL AND trim(p.image_path) <> '' " +
                        "THEN 1 ELSE 0 END, " +
                        "(SELECT g.gtin FROM product_gtins g WHERE g.product_id = p.id " +
                        "ORDER BY g.is_primary DESC, g.gtin LIMIT 1), " +
                        "(SELECT COUNT(*) FROM product_gtins g WHERE g.product_id = p.id), " +
                        "(SELECT COUNT(*) FROM merchant_product_codes c " +
                        "WHERE c.product_id = p.id), " +
                        "(SELECT COUNT(*) FROM purchase_items i " +
                        "JOIN purchases purchase_history " +
                        "ON purchase_history.id = i.purchase_id " +
                        "WHERE i.product_id = p.id " +
                        "AND purchase_history.archived_at IS NULL), " +
                        "CASE WHEN p.brand IS NULL OR trim(p.brand) = '' OR " +
                        "NOT EXISTS (SELECT 1 FROM shopping_item_products category_link " +
                        "WHERE category_link.product_id = p.id) THEN 1 ELSE 0 END " +
                        "FROM products p " + where +
                        " ORDER BY p.name COLLATE LOCALIZED, p.id LIMIT ? OFFSET ?",
                arguments.toArray(new String[arguments.size()]));
        try {
            List<ProductCatalogItem> products = new ArrayList<ProductCatalogItem>();
            while (cursor.moveToNext()) {
                products.add(new ProductCatalogItem(
                        cursor.getLong(0),
                        cursor.getString(1),
                        cursor.getLong(2),
                        cursor.getString(3),
                        cursor.getString(4),
                        cursor.isNull(5) ? null : cursor.getLong(5),
                        cursor.getString(6),
                        cursor.getInt(7) == 1,
                        cursor.getString(8),
                        cursor.getInt(9),
                        cursor.getInt(10),
                        cursor.getInt(11),
                        cursor.getInt(12) == 1));
            }
            return products;
        } finally {
            cursor.close();
        }
    }

    public long countCatalog(String query, String filter) {
        List<String> arguments = new ArrayList<String>();
        String where = catalogWhere(query, filter, arguments);
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT COUNT(*) FROM products p " + where,
                arguments.toArray(new String[arguments.size()]));
        try {
            cursor.moveToFirst();
            return cursor.getLong(0);
        } finally {
            cursor.close();
        }
    }

    private String catalogWhere(String query, String filter, List<String> arguments) {
        List<String> conditions = new ArrayList<String>();
        String term = query == null ? "" : query.trim();
        if (term.length() > 0) {
            String pattern = "%" + escapeLike(term) + "%";
            conditions.add("(p.name LIKE ? ESCAPE '\\' OR p.brand LIKE ? ESCAPE '\\' " +
                    "OR p.category LIKE ? ESCAPE '\\' " +
                    "OR EXISTS (SELECT 1 FROM product_gtins g WHERE g.product_id = p.id " +
                    "AND g.gtin LIKE ? ESCAPE '\\') " +
                    "OR EXISTS (SELECT 1 FROM product_local_codes l WHERE l.product_id = p.id " +
                    "AND l.code LIKE ? ESCAPE '\\') " +
                    "OR EXISTS (SELECT 1 FROM merchant_product_codes c " +
                    "WHERE c.product_id = p.id AND c.merchant_code LIKE ? ESCAPE '\\'))");
            for (int index = 0; index < 6; index++) arguments.add(pattern);
        }
        if ("missing-image".equals(filter)) {
            conditions.add("(p.image_path IS NULL OR trim(p.image_path) = '')");
        } else if ("incomplete".equals(filter)) {
            conditions.add("(p.brand IS NULL OR trim(p.brand) = '' OR " +
                    "NOT EXISTS (SELECT 1 FROM shopping_item_products category_link " +
                    "WHERE category_link.product_id = p.id))");
        }
        if (conditions.isEmpty()) return "";
        StringBuilder where = new StringBuilder("WHERE ");
        for (int index = 0; index < conditions.size(); index++) {
            if (index > 0) where.append(" AND ");
            where.append(conditions.get(index));
        }
        return where.toString();
    }

    public long createCanonicalProduct(String name, String brand, Long categoryId,
                                       String unit, long plannedPriceCents, String gtin) {
        if (plannedPriceCents < 0) throw new IllegalArgumentException("Preço inválido");
        String normalizedGtin = null;
        if (gtin != null && gtin.trim().length() > 0) {
            normalizedGtin = GtinValidator.normalize(gtin);
        }
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            if (normalizedGtin != null && codeOwner(db, "product_gtins",
                    "gtin", normalizedGtin) != null) {
                throw new IllegalArgumentException("GTIN já associado a outro produto");
            }
            long now = System.currentTimeMillis();
            ContentValues values = new ContentValues();
            values.put("name", requireCode(name, "Nome do produto inválido"));
            values.put("price_cents", plannedPriceCents);
            values.put("brand", emptyToNull(brand));
            values.putNull("category");
            values.put("unit", normalizeUnit(unit));
            values.put("created_at", now);
            values.put("updated_at", now);
            long productId = db.insertOrThrow("products", null, values);
            setCategory(db, productId, categoryId);
            if (normalizedGtin != null) {
                ContentValues code = new ContentValues();
                code.put("gtin", normalizedGtin);
                code.put("product_id", productId);
                code.put("is_primary", 1);
                code.put("created_at", now);
                db.insertOrThrow("product_gtins", null, code);
            }
            db.setTransactionSuccessful();
            return productId;
        } finally {
            db.endTransaction();
        }
    }

    public boolean updateCatalogDetails(long productId, String name, String brand,
                                        Long categoryId, String unit,
                                        long plannedPriceCents) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        if (plannedPriceCents < 0) throw new IllegalArgumentException("Preço inválido");
        ContentValues values = new ContentValues();
        values.put("name", requireCode(name, "Nome do produto inválido"));
        values.put("price_cents", plannedPriceCents);
        values.put("brand", emptyToNull(brand));
        values.put("unit", normalizeUnit(unit));
        values.put("updated_at", System.currentTimeMillis());
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            boolean updated = db.update(
                    "products", values, "id = ?",
                    new String[]{String.valueOf(productId)}) == 1;
            if (updated) setCategory(db, productId, categoryId);
            db.setTransactionSuccessful();
            return updated;
        } finally {
            db.endTransaction();
        }
    }

    private void setCategory(SQLiteDatabase db, long productId, Long categoryId) {
        db.delete("shopping_item_products", "product_id = ?",
                new String[]{String.valueOf(productId)});
        ContentValues product = new ContentValues();
        if (categoryId == null) {
            product.putNull("category");
            db.update("products", product, "id = ?",
                    new String[]{String.valueOf(productId)});
            return;
        }

        Cursor category = db.rawQuery(
                "SELECT name FROM shopping_items WHERE id = ? AND active = 1",
                new String[]{String.valueOf(categoryId)});
        Cursor order = null;
        try {
            if (!category.moveToFirst()) {
                throw new IllegalArgumentException("Categoria não encontrada");
            }
            order = db.rawQuery(
                    "SELECT COALESCE(MAX(preference_order), 0) + 1 " +
                            "FROM shopping_item_products WHERE shopping_item_id = ?",
                    new String[]{String.valueOf(categoryId)});
            order.moveToFirst();
            ContentValues association = new ContentValues();
            association.put("shopping_item_id", categoryId);
            association.put("product_id", productId);
            association.put("preference_order", order.getInt(0));
            association.put("linked_at", System.currentTimeMillis());
            db.insertOrThrow("shopping_item_products", null, association);

            product.put("category", category.getString(0));
            db.update("products", product, "id = ?",
                    new String[]{String.valueOf(productId)});
        } finally {
            if (order != null) order.close();
            category.close();
        }
    }

    private Long codeOwner(SQLiteDatabase db, String table, String column, String code) {
        Cursor cursor = db.rawQuery(
                "SELECT product_id FROM " + table + " WHERE " + column + " = ?",
                new String[]{code});
        try {
            return cursor.moveToFirst() ? cursor.getLong(0) : null;
        } finally {
            cursor.close();
        }
    }

    public ProductDetails findDetails(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        SQLiteDatabase db = helper.getReadableDatabase();
        Cursor product = db.rawQuery(
                "SELECT id, name, price_cents, brand, category, " +
                        "(SELECT link.shopping_item_id FROM shopping_item_products link " +
                        "WHERE link.product_id = products.id LIMIT 1), " +
                        "unit, created_at, updated_at, " +
                        "image_path, image_source, image_source_url, image_updated_at " +
                        "FROM products WHERE id = ?",
                new String[]{String.valueOf(productId)});
        try {
            if (!product.moveToFirst()) return null;
            return new ProductDetails(
                    product.getLong(0),
                    product.getString(1),
                    product.getLong(2),
                    product.getString(3),
                    product.getString(4),
                    product.isNull(5) ? null : product.getLong(5),
                    product.getString(6),
                    product.getLong(7),
                    product.getLong(8),
                    product.getString(9),
                    product.getString(10),
                    product.getString(11),
                    product.getString(12),
                    findPrimaryGtin(db, productId),
                    findGtins(db, productId),
                    findCodes(db, "product_local_codes", "code", productId),
                    findMerchantCodes(db, productId),
                    findPurchaseOccurrences(db, productId));
        } finally {
            product.close();
        }
    }

    public ProductDeletionImpact findDeletionImpact(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        return findDeletionImpact(helper.getReadableDatabase(), productId);
    }

    public ProductDeletionImpact deleteProductAndReleaseItems(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            ProductDeletionImpact impact = findDeletionImpact(db, productId);
            if (impact == null) {
                throw new IllegalArgumentException("Produto não encontrado");
            }
            long snapshotCountBefore = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items", null);
            long unlinkedCountBefore = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items WHERE product_id IS NULL", null);
            if (db.delete("products", "id = ?",
                    new String[]{String.valueOf(productId)}) != 1) {
                throw new IllegalStateException("Não foi possível excluir o produto");
            }
            long snapshotCountAfter = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items", null);
            long unlinkedCountAfter = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items WHERE product_id IS NULL", null);
            PurchaseSnapshotIntegrity.requireProductReleasePreserved(
                    snapshotCountBefore, snapshotCountAfter,
                    unlinkedCountBefore, unlinkedCountAfter,
                    impact.linkedPurchaseItemCount);
            db.setTransactionSuccessful();
            return impact;
        } finally {
            db.endTransaction();
        }
    }

    public ProductSourceReleaseResult releasePurchaseSource(
            long productId, long merchantId, String merchantCode) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        if (merchantId <= 0) {
            throw new IllegalArgumentException("Estabelecimento inválido");
        }
        String code = requireCode(
                merchantCode, "Código do estabelecimento inválido");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            String sourceWhere =
                    "product_id = ? AND merchant_code = ? AND purchase_id IN " +
                            "(SELECT id FROM purchases WHERE merchant_id = ?)";
            String[] sourceArguments = new String[]{
                    String.valueOf(productId), code, String.valueOf(merchantId)
            };
            long expectedReleasedItems = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items WHERE " + sourceWhere,
                    sourceArguments);
            if (expectedReleasedItems == 0) {
                throw new IllegalArgumentException(
                        "Fonte comercial não encontrada neste produto");
            }
            long preservedPurchaseCount = scalarCount(
                    db, "SELECT COUNT(DISTINCT purchase_id) FROM purchase_items WHERE " +
                            sourceWhere, sourceArguments);
            long snapshotCountBefore = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items", null);
            long unlinkedCountBefore = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items WHERE product_id IS NULL", null);

            ContentValues release = new ContentValues();
            release.putNull("product_id");
            int releasedItemCount = db.update(
                    "purchase_items", release, sourceWhere, sourceArguments);
            db.delete("merchant_product_codes",
                    "merchant_id = ? AND merchant_code = ? AND product_id = ?",
                    new String[]{String.valueOf(merchantId), code,
                            String.valueOf(productId)});

            long snapshotCountAfter = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items", null);
            long unlinkedCountAfter = scalarCount(
                    db, "SELECT COUNT(*) FROM purchase_items WHERE product_id IS NULL", null);
            PurchaseSnapshotIntegrity.requireProductReleasePreserved(
                    snapshotCountBefore, snapshotCountAfter,
                    unlinkedCountBefore, unlinkedCountAfter,
                    expectedReleasedItems);
            db.setTransactionSuccessful();
            return new ProductSourceReleaseResult(
                    productId, merchantId, code, releasedItemCount,
                    (int) preservedPurchaseCount);
        } finally {
            db.endTransaction();
        }
    }

    private ProductDeletionImpact findDeletionImpact(SQLiteDatabase db, long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT p.name, p.image_path, " +
                        "(SELECT o.purchase_item_id FROM product_creation_origins o " +
                        "WHERE o.product_id = p.id), " +
                        "(SELECT COUNT(*) FROM purchase_items i " +
                        "WHERE i.product_id = p.id), " +
                        "(SELECT COUNT(DISTINCT i.purchase_id) FROM purchase_items i " +
                        "WHERE i.product_id = p.id), " +
                        "(SELECT COUNT(*) FROM product_gtins g WHERE g.product_id = p.id), " +
                        "(SELECT COUNT(*) FROM product_local_codes l " +
                        "WHERE l.product_id = p.id), " +
                        "(SELECT COUNT(*) FROM merchant_product_codes m " +
                        "WHERE m.product_id = p.id), " +
                        "(SELECT COUNT(*) FROM shopping_item_products c " +
                        "WHERE c.product_id = p.id) " +
                        "FROM products p WHERE p.id = ?",
                new String[]{String.valueOf(productId)});
        try {
            if (!cursor.moveToFirst()) return null;
            return new ProductDeletionImpact(
                    productId,
                    cursor.getString(0),
                    cursor.isNull(2) ? null : cursor.getLong(2),
                    cursor.getInt(3),
                    cursor.getInt(4),
                    cursor.getInt(5),
                    cursor.getInt(6),
                    cursor.getInt(7),
                    cursor.getInt(8),
                    cursor.getString(1));
        } finally {
            cursor.close();
        }
    }

    private long scalarCount(SQLiteDatabase db, String sql, String[] arguments) {
        Cursor cursor = db.rawQuery(sql, arguments);
        try {
            cursor.moveToFirst();
            return cursor.getLong(0);
        } finally {
            cursor.close();
        }
    }

    private String findPrimaryGtin(SQLiteDatabase db, long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT gtin FROM product_gtins WHERE product_id = ? " +
                        "ORDER BY is_primary DESC, gtin LIMIT 1",
                new String[]{String.valueOf(productId)});
        try {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        } finally {
            cursor.close();
        }
    }

    private List<String> findGtins(SQLiteDatabase db, long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT gtin FROM product_gtins WHERE product_id = ? " +
                        "ORDER BY is_primary DESC, gtin",
                new String[]{String.valueOf(productId)});
        try {
            List<String> gtins = new ArrayList<String>();
            while (cursor.moveToNext()) gtins.add(cursor.getString(0));
            return gtins;
        } finally {
            cursor.close();
        }
    }

    public String findImagePath(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT image_path FROM products WHERE id = ?",
                new String[]{String.valueOf(productId)});
        try {
            return cursor.moveToFirst() ? cursor.getString(0) : null;
        } finally {
            cursor.close();
        }
    }

    public void saveUploadedImage(long productId, String relativePath, String mimeType,
                                  byte[] imageData, int width, int height,
                                  long createdAt, String updatedAt) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        if (relativePath == null || mimeType == null || imageData == null ||
                imageData.length == 0 || width <= 0 || height <= 0) {
            throw new IllegalArgumentException("Imagem inválida");
        }
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            Cursor product = db.rawQuery("SELECT 1 FROM products WHERE id = ?",
                    new String[]{String.valueOf(productId)});
            try {
                if (!product.moveToFirst()) {
                    throw new IllegalArgumentException("Produto não encontrado");
                }
            } finally {
                product.close();
            }

            ContentValues image = new ContentValues();
            image.put("product_id", productId);
            image.put("mime_type", mimeType);
            image.put("image_data", imageData);
            image.put("width", width);
            image.put("height", height);
            image.put("created_at", createdAt);
            db.insertWithOnConflict("product_images", null, image,
                    SQLiteDatabase.CONFLICT_REPLACE);

            ContentValues productImage = new ContentValues();
            productImage.put("image_path", relativePath);
            productImage.put("image_source", "Envio manual");
            productImage.putNull("image_source_url");
            productImage.put("image_updated_at", updatedAt);
            productImage.put("updated_at", createdAt);
            if (db.update("products", productImage, "id = ?",
                    new String[]{String.valueOf(productId)}) != 1) {
                throw new IllegalStateException("Produto não encontrado");
            }
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public String clearImage(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            String oldPath = findImagePath(productId);
            db.delete("product_images", "product_id = ?",
                    new String[]{String.valueOf(productId)});
            ContentValues values = new ContentValues();
            values.putNull("image_path");
            values.putNull("image_source");
            values.putNull("image_source_url");
            values.putNull("image_updated_at");
            values.put("updated_at", System.currentTimeMillis());
            if (db.update("products", values, "id = ?",
                    new String[]{String.valueOf(productId)}) != 1) {
                throw new IllegalArgumentException("Produto não encontrado");
            }
            db.setTransactionSuccessful();
            return oldPath;
        } finally {
            db.endTransaction();
        }
    }

    public ProductImageData findStoredImage(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT i.product_id, p.image_path, i.mime_type, i.image_data, " +
                        "i.width, i.height FROM product_images i " +
                        "JOIN products p ON p.id = i.product_id WHERE i.product_id = ?",
                new String[]{String.valueOf(productId)});
        try {
            return cursor.moveToFirst() ? readStoredImage(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    public List<ProductImageData> listStoredImages() {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                "SELECT i.product_id, p.image_path, i.mime_type, i.image_data, " +
                        "i.width, i.height FROM product_images i " +
                        "JOIN products p ON p.id = i.product_id ORDER BY i.product_id", null);
        try {
            List<ProductImageData> images = new ArrayList<ProductImageData>();
            while (cursor.moveToNext()) images.add(readStoredImage(cursor));
            return images;
        } finally {
            cursor.close();
        }
    }

    private ProductImageData readStoredImage(Cursor cursor) {
        return new ProductImageData(cursor.getLong(0), cursor.getString(1),
                cursor.getString(2), cursor.getBlob(3), cursor.getInt(4),
                cursor.getInt(5));
    }

    private List<String> findCodes(SQLiteDatabase db, String table, String column,
                                   long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT " + column + " FROM " + table +
                        " WHERE product_id = ? ORDER BY " + column,
                new String[]{String.valueOf(productId)});
        try {
            List<String> codes = new ArrayList<String>();
            while (cursor.moveToNext()) codes.add(cursor.getString(0));
            return codes;
        } finally {
            cursor.close();
        }
    }

    private List<MerchantCodeAssociation> findMerchantCodes(SQLiteDatabase db,
                                                             long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT m.id, m.cnpj, m.name, c.merchant_code, c.confirmed_at " +
                        "FROM merchant_product_codes c " +
                        "JOIN merchants m ON m.id = c.merchant_id " +
                        "WHERE c.product_id = ? " +
                        "ORDER BY m.name COLLATE LOCALIZED, m.cnpj, c.merchant_code",
                new String[]{String.valueOf(productId)});
        try {
            List<MerchantCodeAssociation> codes =
                    new ArrayList<MerchantCodeAssociation>();
            while (cursor.moveToNext()) {
                codes.add(new MerchantCodeAssociation(
                        cursor.getLong(0),
                        cursor.getString(1),
                        cursor.getString(2),
                        cursor.getString(3),
                        cursor.getLong(4)));
            }
            return codes;
        } finally {
            cursor.close();
        }
    }

    private List<ProductPurchaseOccurrence> findPurchaseOccurrences(SQLiteDatabase db,
                                                                    long productId) {
        Cursor cursor = db.rawQuery(
                "SELECT i.id, n.id, n.issued_at, n.created_at, m.cnpj, m.name, " +
                        "i.receipt_description, i.quantity, i.unit, i.unit_price_cents, " +
                        "i.discount_cents, i.total_cents " +
                        "FROM purchase_items i " +
                        "JOIN purchases n ON n.id = i.purchase_id " +
                        "JOIN merchants m ON m.id = n.merchant_id " +
                        "WHERE i.product_id = ? AND n.archived_at IS NULL " +
                        "ORDER BY COALESCE(n.issued_at, n.created_at) DESC, i.id DESC",
                new String[]{String.valueOf(productId)});
        try {
            List<ProductPurchaseOccurrence> occurrences =
                    new ArrayList<ProductPurchaseOccurrence>();
            while (cursor.moveToNext()) {
                occurrences.add(new ProductPurchaseOccurrence(
                        cursor.getLong(0),
                        cursor.getLong(1),
                        cursor.isNull(2) ? null : cursor.getLong(2),
                        cursor.getLong(3),
                        cursor.getString(4),
                        cursor.getString(5),
                        cursor.getString(6),
                        cursor.getString(7),
                        cursor.getString(8),
                        cursor.getLong(9),
                        cursor.getLong(10),
                        cursor.getLong(11)));
            }
            return occurrences;
        } finally {
            cursor.close();
        }
    }

    public Product findByGtin(String value) {
        if (!GtinValidator.isValid(value)) return null;
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                PRODUCT_SELECT + "JOIN product_gtins matched ON matched.product_id = p.id " +
                        "WHERE matched.gtin = ?", new String[]{value.trim()});
        try {
            return cursor.moveToFirst() ? readProduct(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    public Product findByMerchantCode(String cnpj, String merchantCode) {
        String normalizedCnpj = normalizeCnpj(cnpj);
        String normalizedCode = requireCode(merchantCode, "Código do estabelecimento inválido");
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                PRODUCT_SELECT + "JOIN merchant_product_codes mpc ON mpc.product_id = p.id " +
                        "JOIN merchants m ON m.id = mpc.merchant_id " +
                        "WHERE m.cnpj = ? AND mpc.merchant_code = ?",
                new String[]{normalizedCnpj, normalizedCode});
        try {
            return cursor.moveToFirst() ? readProduct(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    public boolean associateGtin(long productId, String value) {
        String gtin = GtinValidator.normalize(value);
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor owner = null;
        Cursor count = null;
        try {
            if (!productExists(db, productId)) {
                throw new IllegalArgumentException("Produto não encontrado");
            }
            owner = db.rawQuery(
                    "SELECT product_id FROM product_gtins WHERE gtin = ?",
                    new String[]{gtin});
            if (owner.moveToFirst()) {
                if (owner.getLong(0) == productId) {
                    throw new IllegalArgumentException("GTIN já associado a este produto");
                }
                throw new IllegalArgumentException("GTIN já associado a outro produto");
            }
            count = db.rawQuery(
                    "SELECT COUNT(*) FROM product_gtins WHERE product_id = ?",
                    new String[]{String.valueOf(productId)});
            count.moveToFirst();
            ContentValues values = new ContentValues();
            values.put("gtin", gtin);
            values.put("product_id", productId);
            values.put("is_primary", count.getInt(0) == 0 ? 1 : 0);
            values.put("created_at", System.currentTimeMillis());
            db.insertOrThrow("product_gtins", null, values);
            touchProduct(db, productId);
            db.setTransactionSuccessful();
            return true;
        } finally {
            if (count != null) count.close();
            if (owner != null) owner.close();
            db.endTransaction();
        }
    }

    public void setPrimaryGtin(long productId, String value) {
        String gtin = GtinValidator.normalize(value);
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            requireProductGtin(db, productId, gtin);
            ContentValues clear = new ContentValues();
            clear.put("is_primary", 0);
            db.update("product_gtins", clear, "product_id = ?",
                    new String[]{String.valueOf(productId)});
            ContentValues primary = new ContentValues();
            primary.put("is_primary", 1);
            db.update("product_gtins", primary, "product_id = ? AND gtin = ?",
                    new String[]{String.valueOf(productId), gtin});
            touchProduct(db, productId);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
    }

    public void removeGtin(long productId, String value) {
        String gtin = GtinValidator.normalize(value);
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        Cursor current = null;
        Cursor replacement = null;
        try {
            current = db.rawQuery(
                    "SELECT is_primary FROM product_gtins " +
                            "WHERE product_id = ? AND gtin = ?",
                    new String[]{String.valueOf(productId), gtin});
            if (!current.moveToFirst()) {
                throw new IllegalArgumentException("GTIN não associado a este produto");
            }
            boolean wasPrimary = current.getInt(0) == 1;
            db.delete("product_gtins", "product_id = ? AND gtin = ?",
                    new String[]{String.valueOf(productId), gtin});
            if (wasPrimary) {
                replacement = db.rawQuery(
                        "SELECT gtin FROM product_gtins WHERE product_id = ? " +
                                "ORDER BY gtin LIMIT 1",
                        new String[]{String.valueOf(productId)});
                if (replacement.moveToFirst()) {
                    ContentValues primary = new ContentValues();
                    primary.put("is_primary", 1);
                    db.update("product_gtins", primary,
                            "product_id = ? AND gtin = ?",
                            new String[]{String.valueOf(productId),
                                    replacement.getString(0)});
                }
            }
            touchProduct(db, productId);
            db.setTransactionSuccessful();
        } finally {
            if (replacement != null) replacement.close();
            if (current != null) current.close();
            db.endTransaction();
        }
    }

    private void requireProductGtin(SQLiteDatabase db, long productId, String gtin) {
        Cursor cursor = db.rawQuery(
                "SELECT 1 FROM product_gtins WHERE product_id = ? AND gtin = ?",
                new String[]{String.valueOf(productId), gtin});
        try {
            if (!cursor.moveToFirst()) {
                throw new IllegalArgumentException("GTIN não associado a este produto");
            }
        } finally {
            cursor.close();
        }
    }

    private void touchProduct(SQLiteDatabase db, long productId) {
        ContentValues values = new ContentValues();
        values.put("updated_at", System.currentTimeMillis());
        db.update("products", values, "id = ?",
                new String[]{String.valueOf(productId)});
    }

    public boolean associateMerchantCode(long productId, String cnpj, String merchantName,
                                         String merchantCode) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            if (!productExists(db, productId)) return false;
            long merchantId = getOrCreateMerchant(db, normalizeCnpj(cnpj), merchantName);
            ContentValues association = new ContentValues();
            association.put("merchant_id", merchantId);
            association.put("merchant_code",
                    requireCode(merchantCode, "Código do estabelecimento inválido"));
            association.put("product_id", productId);
            association.put("confirmed_at", System.currentTimeMillis());
            long result = db.insertWithOnConflict("merchant_product_codes", null, association,
                    SQLiteDatabase.CONFLICT_IGNORE);
            db.setTransactionSuccessful();
            return result != -1;
        } finally {
            db.endTransaction();
        }
    }

    public List<Product> search(String query, int limit) {
        return search(query, limit, false);
    }

    public List<Product> searchUnassigned(String query, int limit) {
        return search(query, limit, true);
    }

    private List<Product> search(String query, int limit, boolean onlyUnassigned) {
        int safeLimit = Math.max(1, Math.min(limit, 100));
        String term = "%" + escapeLike(query == null ? "" : query.trim()) + "%";
        String availability = onlyUnassigned ?
                " AND NOT EXISTS (SELECT 1 FROM shopping_item_products available " +
                        "WHERE available.product_id = p.id) " : " ";
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                PRODUCT_SELECT + "WHERE (p.name LIKE ? ESCAPE '\\' " +
                        "OR p.brand LIKE ? ESCAPE '\\' OR p.category LIKE ? ESCAPE '\\' " +
                        "OR EXISTS (SELECT 1 FROM product_gtins g WHERE g.product_id = p.id " +
                        "AND g.gtin LIKE ? ESCAPE '\\') " +
                        "OR EXISTS (SELECT 1 FROM product_local_codes l WHERE l.product_id = p.id " +
                        "AND l.code LIKE ? ESCAPE '\\') " +
                        "OR EXISTS (SELECT 1 FROM merchant_product_codes m " +
                        "WHERE m.product_id = p.id AND m.merchant_code LIKE ? ESCAPE '\\') " +
                        "OR EXISTS (SELECT 1 FROM purchase_items i " +
                        "JOIN purchases purchase_search ON purchase_search.id = i.purchase_id " +
                        "WHERE i.product_id = p.id AND purchase_search.archived_at IS NULL AND " +
                        "i.receipt_description LIKE ? ESCAPE '\\')) " +
                        availability +
                        "ORDER BY p.name COLLATE LOCALIZED, p.id LIMIT " + safeLimit,
                new String[]{term, term, term, term, term, term, term});
        List<Product> products = new ArrayList<Product>();
        try {
            while (cursor.moveToNext()) products.add(readProduct(cursor));
        } finally {
            cursor.close();
        }
        return products;
    }

    public boolean updateDetails(long productId, String name, String brand,
                                 String category, String unit) {
        ContentValues values = new ContentValues();
        values.put("name", requireCode(name, "Nome do produto inválido"));
        values.put("brand", emptyToNull(brand));
        values.put("category", emptyToNull(category));
        values.put("unit", normalizeUnit(unit));
        values.put("updated_at", System.currentTimeMillis());
        return helper.getWritableDatabase().update(
                "products", values, "id = ?", new String[]{String.valueOf(productId)}) == 1;
    }

    public boolean updateUnit(long productId, String unit) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inv\u00e1lido");
        ContentValues values = new ContentValues();
        values.put("unit", normalizeUnit(unit));
        values.put("updated_at", System.currentTimeMillis());
        return helper.getWritableDatabase().update(
                "products", values, "id = ?", new String[]{String.valueOf(productId)}) == 1;
    }

    public boolean updateDetails(String code, String name, String brand,
                                 String category, String unit) {
        Product product = findByBarcode(code);
        return product != null && updateDetails(product.id, name, brand, category, unit);
    }

    public boolean insert(Product product) {
        SQLiteDatabase db = helper.getWritableDatabase();
        db.beginTransaction();
        try {
            long now = System.currentTimeMillis();
            ContentValues values = new ContentValues();
            values.put("name", requireCode(product.name, "Nome do produto inválido"));
            values.put("price_cents", product.priceCents);
            values.put("brand", emptyToNull(product.brand));
            values.put("category", emptyToNull(product.category));
            values.put("unit", normalizeUnit(product.unit));
            values.put("created_at", now);
            values.put("updated_at", now);
            long productId = db.insertOrThrow("products", null, values);
            if (product.barcode != null && product.barcode.trim().length() > 0) {
                ContentValues code = new ContentValues();
                boolean isGtin = GtinValidator.isValid(product.barcode);
                if (!isGtin && !product.barcode.trim().startsWith("INT:")) {
                    throw new IllegalArgumentException(
                            "Código não GTIN exige associação com estabelecimento");
                }
                code.put(isGtin ? "gtin" : "code", product.barcode.trim());
                code.put("product_id", productId);
                if (isGtin) code.put("is_primary", 1);
                code.put("created_at", now);
                db.insertOrThrow(isGtin ? "product_gtins" : "product_local_codes", null, code);
            }
            db.setTransactionSuccessful();
            return true;
        } finally {
            db.endTransaction();
        }
    }

    static long getOrCreateMerchant(SQLiteDatabase db, String cnpj, String merchantName) {
        Cursor cursor = db.rawQuery("SELECT id FROM merchants WHERE cnpj = ?",
                new String[]{cnpj});
        try {
            if (cursor.moveToFirst()) {
                long id = cursor.getLong(0);
                if (merchantName != null && merchantName.trim().length() > 0) {
                    ContentValues update = new ContentValues();
                    update.put("name", merchantName.trim());
                    update.put("updated_at", System.currentTimeMillis());
                    db.update("merchants", update, "id = ?",
                            new String[]{String.valueOf(id)});
                }
                return id;
            }
        } finally {
            cursor.close();
        }
        long now = System.currentTimeMillis();
        ContentValues merchant = new ContentValues();
        merchant.put("cnpj", cnpj);
        merchant.put("name", emptyToNullStatic(merchantName));
        merchant.put("created_at", now);
        merchant.put("updated_at", now);
        return db.insertOrThrow("merchants", null, merchant);
    }

    static String normalizeCnpj(String value) {
        if (value == null) throw new IllegalArgumentException("CNPJ obrigatório");
        String digits = value.replaceAll("[^0-9]", "");
        if (digits.length() != 14) throw new IllegalArgumentException("CNPJ inválido");
        return digits;
    }

    private Product findByLocalCode(String code) {
        Cursor cursor = helper.getReadableDatabase().rawQuery(
                PRODUCT_SELECT + "JOIN product_local_codes matched ON matched.product_id = p.id " +
                        "WHERE matched.code = ?", new String[]{code});
        try {
            return cursor.moveToFirst() ? readProduct(cursor) : null;
        } finally {
            cursor.close();
        }
    }

    private boolean productExists(SQLiteDatabase db, long productId) {
        Cursor cursor = db.rawQuery("SELECT 1 FROM products WHERE id = ?",
                new String[]{String.valueOf(productId)});
        try {
            return cursor.moveToFirst();
        } finally {
            cursor.close();
        }
    }

    private Product readProduct(Cursor cursor) {
        return new Product(cursor.getLong(0), cursor.getString(1), cursor.getString(2),
                cursor.getLong(3), cursor.getString(4), cursor.getString(5),
                cursor.getString(6));
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private String normalizeUnit(String value) {
        return UnitNormalizer.normalize(value);
    }

    private String emptyToNull(String value) {
        return emptyToNullStatic(value);
    }

    private static String emptyToNullStatic(String value) {
        return value == null || value.trim().length() == 0 ? null : value.trim();
    }

    private String requireCode(String value, String message) {
        if (value == null || value.trim().length() == 0) throw new IllegalArgumentException(message);
        return value.trim();
    }
}
