package br.com.dragonboard.listacompras.server;

import android.content.Context;
import android.content.Intent;
import android.util.Log;

import br.com.dragonboard.listacompras.MainActivity;
import br.com.dragonboard.listacompras.ShoppingDb;
import br.com.dragonboard.listacompras.CartItem;
import br.com.dragonboard.listacompras.CategoryPriceReport;
import br.com.dragonboard.listacompras.DashboardSummary;
import br.com.dragonboard.listacompras.AssociationResult;
import br.com.dragonboard.listacompras.PendingAssociationPage;
import br.com.dragonboard.listacompras.PendingPurchaseItem;
import br.com.dragonboard.listacompras.Product;
import br.com.dragonboard.listacompras.ProductCatalogItem;
import br.com.dragonboard.listacompras.ProductCatalogPage;
import br.com.dragonboard.listacompras.ProductDeletionImpact;
import br.com.dragonboard.listacompras.PurchaseDetails;
import br.com.dragonboard.listacompras.PurchaseHistoryPage;
import br.com.dragonboard.listacompras.PurchaseItemSnapshot;
import br.com.dragonboard.listacompras.PurchaseSummary;
import br.com.dragonboard.listacompras.MerchantCodeAssociation;
import br.com.dragonboard.listacompras.ProductDetails;
import br.com.dragonboard.listacompras.ProductImageData;
import br.com.dragonboard.listacompras.ProductPurchaseOccurrence;
import br.com.dragonboard.listacompras.ProductPurchaseSource;
import br.com.dragonboard.listacompras.ProductSourceReleaseResult;
import br.com.dragonboard.listacompras.MerchantSpending;
import br.com.dragonboard.listacompras.MonthlySpending;
import br.com.dragonboard.listacompras.ProductPricePoint;
import br.com.dragonboard.listacompras.ProductPriceReport;
import br.com.dragonboard.listacompras.ProductPriceSeries;
import br.com.dragonboard.listacompras.ReportPeriod;
import br.com.dragonboard.listacompras.SpendingReport;
import br.com.dragonboard.listacompras.CategorySpending;
import br.com.dragonboard.listacompras.ShoppingItem;
import br.com.dragonboard.listacompras.ShoppingItemCode;
import br.com.dragonboard.listacompras.nfce.NfceAccessKeyInfo;
import br.com.dragonboard.listacompras.nfce.NfceImportResult;
import br.com.dragonboard.listacompras.nfce.NfceSpQrCode;
import br.com.dragonboard.listacompras.nfce.QrImageDecoder;
import br.com.dragonboard.listacompras.backup.BackupFilePolicy;
import br.com.dragonboard.listacompras.backup.BackupPreferences;
import br.com.dragonboard.listacompras.backup.BackupResult;
import br.com.dragonboard.listacompras.backup.BackupScheduler;
import br.com.dragonboard.listacompras.backup.DatabaseBackupManager;
import br.com.dragonboard.listacompras.service.DashboardService;
import br.com.dragonboard.listacompras.service.NfceImportService;
import br.com.dragonboard.listacompras.service.PendingAssociationService;
import br.com.dragonboard.listacompras.service.ProductDetailsService;
import br.com.dragonboard.listacompras.service.ProductImageService;
import br.com.dragonboard.listacompras.service.ProductCatalogService;
import br.com.dragonboard.listacompras.service.PurchaseHistoryService;
import br.com.dragonboard.listacompras.service.ReportingService;
import br.com.dragonboard.listacompras.service.ShoppingItemService;

import fi.iki.elonen.NanoHTTPD;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.ByteArrayInputStream;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.net.URLEncoder;

public final class LocalHttpServer extends NanoHTTPD {
    public static final int PORT = HttpsConfiguration.HTTPS_PORT;
    private static final long MAX_IMAGE_BYTES = 12L * 1024L * 1024L;
    private static final String LOCAL_REQUEST_HEADER = "x-dragonboard-request";

    private final Context appContext;
    private final DashboardService dashboardService;
    private final ProductDetailsService productDetailsService;
    private final ProductImageService productImageService;
    private final ProductCatalogService productCatalogService;
    private final ShoppingItemService shoppingItemService;
    private final PendingAssociationService pendingAssociationService;
    private final PurchaseHistoryService purchaseHistoryService;
    private final ReportingService reportingService;
    private final NfceImportService nfceImportService;
    private final QrImageDecoder qrImageDecoder;
    private final BackupPreferences backupPreferences;
    private final DatabaseBackupManager databaseBackupManager;
    private final WebAuthenticationService webAuthenticationService;

    public LocalHttpServer(Context context, DashboardService dashboardService,
                           ProductDetailsService productDetailsService,
                           ProductImageService productImageService,
                           ProductCatalogService productCatalogService,
                           ShoppingItemService shoppingItemService,
                           PendingAssociationService pendingAssociationService,
                           PurchaseHistoryService purchaseHistoryService,
                           ReportingService reportingService,
                           NfceImportService nfceImportService,
                           QrImageDecoder qrImageDecoder,
                           BackupPreferences backupPreferences,
                           DatabaseBackupManager databaseBackupManager,
                           WebAuthenticationService webAuthenticationService) {
        super(PORT);
        appContext = context.getApplicationContext();
        this.dashboardService = dashboardService;
        this.productDetailsService = productDetailsService;
        this.productImageService = productImageService;
        this.productCatalogService = productCatalogService;
        this.shoppingItemService = shoppingItemService;
        this.pendingAssociationService = pendingAssociationService;
        this.purchaseHistoryService = purchaseHistoryService;
        this.reportingService = reportingService;
        this.nfceImportService = nfceImportService;
        this.qrImageDecoder = qrImageDecoder;
        this.backupPreferences = backupPreferences;
        this.databaseBackupManager = databaseBackupManager;
        this.webAuthenticationService = webAuthenticationService;
    }

    @Override public Response serve(IHTTPSession session) {
        String uri = session.getUri();
        try {
            boolean readRequest = session.getMethod() == Method.GET ||
                    session.getMethod() == Method.HEAD;
            boolean authenticated = webAuthenticationService.isAuthenticated(
                    session.getCookies().read(WebAuthenticationService.COOKIE_NAME),
                    System.currentTimeMillis());

            if (readRequest && "/health".equals(uri)) {
                return secure(health());
            }
            if (readRequest && "/".equals(uri)) {
                return secure(asset("web/home.html", "text/html; charset=utf-8", false));
            }
            if (readRequest && "/assets/home.css".equals(uri)) {
                return secure(asset("web/home.css", "text/css; charset=utf-8", true));
            }
            if (readRequest && "/assets/home.js".equals(uri)) {
                return secure(asset("web/home.js", "application/javascript; charset=utf-8", true));
            }
            if (readRequest && "/api/v1/public/summary".equals(uri)) {
                // Fixed server-controlled period; query parameters cannot expand public history.
                return secure(json(Response.Status.OK, PublicReportJson.from(
                        reportingService.getSpendingReport(null, null), System.currentTimeMillis())));
            }
            if (readRequest && "/assets/app.css".equals(uri)) {
                return secure(asset("web/app.css", "text/css; charset=utf-8", true));
            }
            if (readRequest && "/assets/login.js".equals(uri)) {
                return secure(asset("web/login.js",
                        "application/javascript; charset=utf-8", true));
            }
            if (readRequest && "/login".equals(uri)) {
                return secure(authenticated ? redirectTo("/painel") :
                        asset("web/login.html", "text/html; charset=utf-8", false));
            }
            if (session.getMethod() == Method.POST &&
                    "/api/v1/auth/login".equals(uri)) {
                if (!"1".equals(session.getHeaders().get(LOCAL_REQUEST_HEADER))) {
                    return secure(jsonError(Response.Status.FORBIDDEN,
                            "Requisição de autenticação não autorizada"));
                }
                return secure(login(session));
            }
            if (session.getMethod() == Method.POST &&
                    "/api/v1/auth/logout".equals(uri)) {
                if (!"1".equals(session.getHeaders().get(LOCAL_REQUEST_HEADER))) {
                    return secure(jsonError(Response.Status.FORBIDDEN,
                            "Requisição local não autorizada"));
                }
                return secure(logout());
            }
            if (!authenticated) {
                return secure(authenticationRequired(uri));
            }
            if (session.getMethod() == Method.GET || session.getMethod() == Method.HEAD) {
                return secure(serveReadRoute(session, uri));
            }
            if (session.getMethod() == Method.POST) {
                if (!"1".equals(session.getHeaders().get(LOCAL_REQUEST_HEADER))) {
                    return secure(jsonError(Response.Status.FORBIDDEN,
                            "Requisição local não autorizada"));
                }
                if ("/api/v1/nfce/decode-qr".equals(uri)) {
                    return secure(decodeQrImage(session));
                }
                if ("/api/v1/nfce/import".equals(uri)) {
                    return secure(importNfce(session));
                }
                if ("/api/v1/backup/select-folder".equals(uri)) {
                    return secure(openNativeBackupAction(
                            MainActivity.ACTION_SELECT_BACKUP_FOLDER));
                }
                if ("/api/v1/backup/run".equals(uri)) {
                    return secure(runBackupNow());
                }
                if ("/api/v1/backup/select-restore".equals(uri)) {
                    return secure(openNativeBackupAction(
                            MainActivity.ACTION_SELECT_RESTORE_FILE));
                }
                if ("/api/v1/backup/forget-folder".equals(uri)) {
                    return secure(forgetBackupFolder());
                }
                Long purchaseId = suffixedPathIdentifier(
                        uri, "/api/v1/purchases/", "/archive");
                if (purchaseId != null) {
                    return secure(setPurchaseArchived(purchaseId, true));
                }
                purchaseId = suffixedPathIdentifier(
                        uri, "/api/v1/purchases/", "/restore");
                if (purchaseId != null) {
                    return secure(setPurchaseArchived(purchaseId, false));
                }
                if ("/api/v1/products".equals(uri)) {
                    return secure(createProduct(session));
                }
                Long imageProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/image/upload");
                if (imageProductId != null) {
                    return secure(uploadProductImage(session, imageProductId));
                }
                imageProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/image/remove");
                if (imageProductId != null) {
                    return secure(removeProductImage(imageProductId));
                }
                Long deleteProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/delete-and-release");
                if (deleteProductId != null) {
                    return secure(deleteProductAndReleaseItems(session, deleteProductId));
                }
                Long sourceProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/purchase-sources/release");
                if (sourceProductId != null) {
                    return secure(releaseProductPurchaseSource(session, sourceProductId));
                }
                Long gtinProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/gtins/add");
                if (gtinProductId != null) {
                    return secure(addProductGtin(session, gtinProductId));
                }
                gtinProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/gtins/primary");
                if (gtinProductId != null) {
                    return secure(setPrimaryProductGtin(session, gtinProductId));
                }
                gtinProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/gtins/remove");
                if (gtinProductId != null) {
                    return secure(removeProductGtin(session, gtinProductId));
                }
                if ("/api/v1/categories".equals(uri) ||
                        "/api/v1/shopping-items".equals(uri)) {
                    return secure(createShoppingItem(session));
                }
                Long shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/categories/", "/update");
                if (shoppingItemId == null) shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/shopping-items/", "/update");
                if (shoppingItemId != null) {
                    return secure(updateShoppingItem(session, shoppingItemId));
                }
                shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/categories/", "/products/add");
                if (shoppingItemId == null) shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/shopping-items/", "/products/add");
                if (shoppingItemId != null) {
                    return secure(associateShoppingItemProduct(session, shoppingItemId));
                }
                shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/categories/", "/products/remove");
                if (shoppingItemId == null) shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/shopping-items/", "/products/remove");
                if (shoppingItemId != null) {
                    return secure(removeShoppingItemProduct(session, shoppingItemId));
                }
                shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/categories/", "/products/primary");
                if (shoppingItemId == null) shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/shopping-items/", "/products/primary");
                if (shoppingItemId != null) {
                    return secure(setPrimaryShoppingItemProduct(session, shoppingItemId));
                }
                shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/categories/", "/products/units/update");
                if (shoppingItemId == null) shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/shopping-items/", "/products/units/update");
                if (shoppingItemId != null) {
                    return secure(updateShoppingItemProductUnits(session, shoppingItemId));
                }
                shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/categories/", "/pending-items/create-product");
                if (shoppingItemId == null) shoppingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/shopping-items/", "/pending-items/create-product");
                if (shoppingItemId != null) {
                    return secure(createPendingProductForShoppingItem(
                            session, shoppingItemId));
                }
                Long catalogProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/update");
                if (catalogProductId != null) {
                    return secure(updateProduct(session, catalogProductId));
                }
                catalogProductId = suffixedPathIdentifier(
                        uri, "/api/v1/products/", "/unit/update");
                if (catalogProductId != null) {
                    return secure(updateProductUnit(session, catalogProductId));
                }
                Long pendingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/pending-items/", "/associate");
                if (pendingItemId != null) {
                    return secure(associatePendingItem(session, pendingItemId));
                }
                pendingItemId = suffixedPathIdentifier(
                        uri, "/api/v1/pending-items/", "/create-product");
                if (pendingItemId != null) {
                    return secure(createProductForPendingItem(session, pendingItemId));
                }
            }
            Response response = text(Response.Status.METHOD_NOT_ALLOWED, "Método não permitido");
            response.addHeader("Allow", "GET, HEAD, POST");
            return secure(response);
        } catch (IllegalArgumentException error) {
            return secure(jsonError(Response.Status.BAD_REQUEST, error.getMessage()));
        } catch (IOException error) {
            Log.w("LocalHttpServer", "Falha de I/O na requisição " + session.getUri(), error);
            return secure(jsonError(Response.Status.SERVICE_UNAVAILABLE,
                    error.getMessage() == null ? "Falha ao consultar a SEFAZ-SP" :
                            error.getMessage()));
        } catch (LinkageError error) {
            return secure(jsonError(Response.Status.INTERNAL_ERROR,
                    "Componente de importação incompatível com este Android"));
        } catch (Exception error) {
            return secure(jsonError(Response.Status.INTERNAL_ERROR,
                    "Não foi possível processar a requisição"));
        }
    }

    private Response login(IHTTPSession session)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        WebAuthenticationService.LoginResult result = webAuthenticationService.login(
                session.getParms().get("username"),
                session.getParms().get("password"),
                session.getRemoteIpAddress(),
                System.currentTimeMillis());
        if (result.retryAfterMillis > 0L) {
            long retryAfterSeconds = Math.max(1L,
                    (result.retryAfterMillis + 999L) / 1000L);
            Response response = jsonError(Response.Status.TOO_MANY_REQUESTS,
                    "Muitas tentativas. Aguarde antes de tentar novamente.");
            response.addHeader("Retry-After", String.valueOf(retryAfterSeconds));
            return response;
        }
        if (!result.authenticated) {
            return jsonError(Response.Status.UNAUTHORIZED, "Usuário ou senha inválidos");
        }
        JSONObject body = new JSONObject();
        body.put("authenticated", true);
        body.put("username", webAuthenticationService.username());
        Response response = json(Response.Status.OK, body);
        response.addHeader("Set-Cookie", sessionCookie(result.token));
        return response;
    }

    private Response logout() throws JSONException {
        JSONObject body = new JSONObject();
        body.put("authenticated", false);
        Response response = json(Response.Status.OK, body);
        response.addHeader("Set-Cookie", WebAuthenticationService.COOKIE_NAME +
                "=; Path=/; Max-Age=0; Secure; HttpOnly; SameSite=Strict");
        return response;
    }

    private Response authenticationRequired(String uri) throws IOException {
        if (uri.startsWith("/api/")) {
            return jsonError(Response.Status.UNAUTHORIZED, "Autenticação necessária");
        }
        return redirectTo("/login?next=" + URLEncoder.encode(uri, "UTF-8"));
    }

    private Response redirectTo(String location) {
        Response response = newFixedLengthResponse(Response.Status.TEMPORARY_REDIRECT,
                "text/plain; charset=utf-8", "");
        response.addHeader("Location", location);
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    private String sessionCookie(String token) {
        return WebAuthenticationService.COOKIE_NAME + "=" + token +
                "; Path=/; Max-Age=" + WebAuthenticationService.SESSION_MAX_AGE_SECONDS +
                "; Secure; HttpOnly; SameSite=Strict";
    }

    private Response serveReadRoute(IHTTPSession session, String uri)
            throws IOException, JSONException {
        if ("/painel".equals(uri)) return asset("web/index.html", "text/html; charset=utf-8", false);
        if ("/compras".equals(uri)) {
            return asset("web/purchases.html", "text/html; charset=utf-8", false);
        }
        if ("/produtos-comprados".equals(uri) || "/pendencias".equals(uri)) {
            return asset("web/pending-items.html", "text/html; charset=utf-8", false);
        }
        if ("/categorias".equals(uri) || "/produtos".equals(uri)) {
            return asset("web/shopping-items.html", "text/html; charset=utf-8", false);
        }
        if ("/produtos-reais".equals(uri)) {
            return asset("web/products.html", "text/html; charset=utf-8", false);
        }
        if ("/configuracoes".equals(uri)) {
            return asset("web/settings.html", "text/html; charset=utf-8", false);
        }
        if ("/relatorios".equals(uri)) {
            return asset("web/reports.html", "text/html; charset=utf-8", false);
        }
        if ("/itens-planejados".equals(uri)) {
            return asset("web/shopping-items.html", "text/html; charset=utf-8", false);
        }
        Long purchasePageId = pathIdentifier(uri, "/compras/");
        if (purchasePageId != null) {
            return asset("web/purchase-details.html", "text/html; charset=utf-8", false);
        }
        Long productPageId = pathIdentifier(uri, "/produtos/");
        if (productPageId != null) {
            return asset("web/product-details.html", "text/html; charset=utf-8", false);
        }
        if ("/assets/app.css".equals(uri)) {
            return asset("web/app.css", "text/css; charset=utf-8", true);
        }
        if ("/assets/app.js".equals(uri)) {
            return asset("web/app.js", "application/javascript; charset=utf-8", true);
        }
        if ("/assets/purchases.js".equals(uri)) {
            return asset("web/purchases.js", "application/javascript; charset=utf-8", true);
        }
        if ("/assets/purchase-details.js".equals(uri)) {
            return asset("web/purchase-details.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/assets/product-details.js".equals(uri)) {
            return asset("web/product-details.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/assets/pending-items.js".equals(uri)) {
            return asset("web/pending-items.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/assets/products.js".equals(uri)) {
            return asset("web/products.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/assets/shopping-items.js".equals(uri)) {
            return asset("web/shopping-items.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/assets/category-combobox.js".equals(uri)) {
            return asset("web/category-combobox.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/assets/settings.js".equals(uri)) {
            return asset("web/settings.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/assets/reports.js".equals(uri)) {
            return asset("web/reports.js",
                    "application/javascript; charset=utf-8", true);
        }
        if ("/health".equals(uri)) return health();
        if ("/api/v1/dashboard".equals(uri)) return dashboard();
        if ("/api/v1/purchases".equals(uri)) return purchases(session);
        if ("/api/v1/pending-items".equals(uri)) return pendingItems(session);
        if ("/api/v1/products".equals(uri)) return productCatalog(session);
        if ("/api/v1/categories".equals(uri) ||
                "/api/v1/shopping-items".equals(uri)) return shoppingItems();
        if ("/api/v1/categories/search".equals(uri)) return searchCategories(session);
        if ("/api/v1/backup/status".equals(uri)) return backupStatus();
        if ("/api/v1/reports/summary".equals(uri)) return spendingReport(session);
        if ("/api/v1/products/search".equals(uri)) return searchProducts(session);
        Long reportProductId = suffixedPathIdentifier(
                uri, "/api/v1/reports/products/", "/prices");
        if (reportProductId != null) {
            return productPriceReport(session, reportProductId);
        }
        Long reportCategoryId = suffixedPathIdentifier(
                uri, "/api/v1/reports/categories/", "/prices");
        if (reportCategoryId != null) {
            return categoryPriceReport(session, reportCategoryId);
        }
        Long purchaseId = pathIdentifier(uri, "/api/v1/purchases/");
        if (purchaseId != null) return purchaseDetails(purchaseId);
        Long productImageId = suffixedPathIdentifier(
                uri, "/api/v1/products/", "/image");
        if (productImageId != null) return productImage(productImageId);
        Long productId = pathIdentifier(uri, "/api/v1/products/");
        if (productId != null) return productDetails(productId);
        return text(Response.Status.NOT_FOUND, "Página não encontrada");
    }

    private Response backupStatus() throws JSONException {
        JSONObject body = new JSONObject();
        body.put("configured", databaseBackupManager.isConfigured());
        body.put("automatic", databaseBackupManager.isConfigured());
        body.put("localConfigured", backupPreferences.isConfigured());
        body.put("cloudConfigured", databaseBackupManager.isCloudConfigured());
        body.put("intervalHours", 24);
        body.put("retentionCount", BackupFilePolicy.MAX_REMOTE_BACKUPS);
        body.put("lastSuccessAt", backupPreferences.getLastSuccessAt() == 0L ?
                JSONObject.NULL : backupPreferences.getLastSuccessAt());
        body.put("lastFileName", nullableJson(backupPreferences.getLastFileName()));
        body.put("lastError", nullableJson(backupPreferences.getLastError()));
        body.put("lastCloudSuccessAt", backupPreferences.getLastCloudSuccessAt() == 0L ?
                JSONObject.NULL : backupPreferences.getLastCloudSuccessAt());
        body.put("databaseVersion", ShoppingDb.DB_VERSION);
        return json(Response.Status.OK, body);
    }

    private Response spendingReport(IHTTPSession session) throws JSONException {
        SpendingReport report = reportingService.getSpendingReport(
                session.getParms().get("from"), session.getParms().get("to"));
        JSONObject body = new JSONObject();
        body.put("period", reportPeriodJson(report.period));
        body.put("totalCents", report.totalCents);
        body.put("purchaseCount", report.purchaseCount);
        body.put("discountCents", report.discountCents);
        body.put("merchantCount", report.merchantCount);
        body.put("averagePurchaseCents", report.averagePurchaseCents);

        JSONArray months = new JSONArray();
        for (MonthlySpending month : report.months) {
            JSONObject item = new JSONObject();
            item.put("month", month.month);
            item.put("totalCents", month.totalCents);
            item.put("purchaseCount", month.purchaseCount);
            months.put(item);
        }
        body.put("months", months);

        JSONArray merchants = new JSONArray();
        for (MerchantSpending merchant : report.merchants) {
            JSONObject item = new JSONObject();
            item.put("merchantId", merchant.merchantId);
            item.put("merchantCnpj", merchant.merchantCnpj);
            item.put("merchantName", nullableJson(merchant.merchantName));
            item.put("totalCents", merchant.totalCents);
            item.put("purchaseCount", merchant.purchaseCount);
            merchants.put(item);
        }
        body.put("merchants", merchants);
        JSONArray categories = new JSONArray();
        for (CategorySpending category : report.categorySpending) {
            JSONObject item = new JSONObject();
            item.put("month", category.month);
            item.put("categoryId", category.categoryId == null ? JSONObject.NULL : category.categoryId);
            item.put("categoryName", category.categoryName);
            item.put("totalCents", category.totalCents);
            categories.put(item);
        }
        body.put("categorySpending", categories);
        body.put("generatedAt", System.currentTimeMillis());
        return json(Response.Status.OK, body);
    }

    private Response productPriceReport(IHTTPSession session, long productId)
            throws JSONException {
        ProductPriceReport report = reportingService.getProductPriceReport(
                productId, session.getParms().get("from"), session.getParms().get("to"));
        if (report == null) {
            return jsonError(Response.Status.NOT_FOUND, "Produto não encontrado");
        }
        JSONObject body = new JSONObject();
        body.put("productId", report.productId);
        body.put("productName", report.productName);
        body.put("brand", nullableJson(report.brand));
        body.put("category", nullableJson(report.category));
        body.put("period", reportPeriodJson(report.period));
        body.put("occurrenceCount", report.occurrenceCount);

        body.put("series", priceSeriesJson(report.series));
        body.put("generatedAt", System.currentTimeMillis());
        return json(Response.Status.OK, body);
    }

    private Response categoryPriceReport(IHTTPSession session, long categoryId)
            throws JSONException {
        CategoryPriceReport report = reportingService.getCategoryPriceReport(
                categoryId, session.getParms().get("from"), session.getParms().get("to"));
        if (report == null) {
            return jsonError(Response.Status.NOT_FOUND, "Categoria n\u00e3o encontrada");
        }
        JSONObject body = new JSONObject();
        body.put("categoryId", report.categoryId);
        body.put("categoryName", report.categoryName);
        body.put("defaultUnit", report.defaultUnit);
        body.put("productCount", report.productCount);
        body.put("period", reportPeriodJson(report.period));
        body.put("occurrenceCount", report.occurrenceCount);
        body.put("series", priceSeriesJson(report.series));
        body.put("generatedAt", System.currentTimeMillis());
        return json(Response.Status.OK, body);
    }

    private JSONArray priceSeriesJson(List<ProductPriceSeries> reportSeries)
            throws JSONException {
        JSONArray series = new JSONArray();
        for (ProductPriceSeries priceSeries : reportSeries) {
            JSONObject jsonSeries = new JSONObject();
            jsonSeries.put("unit", priceSeries.unit);
            jsonSeries.put("firstPriceCents", priceSeries.firstPriceCents);
            jsonSeries.put("latestPriceCents", priceSeries.latestPriceCents);
            jsonSeries.put("minimumPriceCents", priceSeries.minimumPriceCents);
            jsonSeries.put("maximumPriceCents", priceSeries.maximumPriceCents);
            jsonSeries.put("changeCents", priceSeries.changeCents);
            jsonSeries.put("changePercent", priceSeries.changePercent == null ?
                    JSONObject.NULL : priceSeries.changePercent);
            JSONArray points = new JSONArray();
            for (ProductPricePoint point : priceSeries.points) {
                JSONObject item = new JSONObject();
                item.put("purchaseItemId", point.purchaseItemId);
                item.put("purchaseId", point.purchaseId);
                item.put("productId", point.productId == null ? JSONObject.NULL :
                        point.productId);
                item.put("productName", nullableJson(point.productName));
                item.put("effectiveAt", point.effectiveAt);
                item.put("issuedAt", point.issuedAt == null ? JSONObject.NULL :
                        point.issuedAt);
                item.put("importedAt", point.importedAt);
                item.put("merchantCnpj", point.merchantCnpj);
                item.put("merchantName", nullableJson(point.merchantName));
                item.put("quantity", point.quantity);
                item.put("unit", point.unit);
                item.put("unitPriceCents", point.unitPriceCents);
                item.put("discountCents", point.discountCents);
                item.put("totalCents", point.totalCents);
                points.put(item);
            }
            jsonSeries.put("points", points);
            series.put(jsonSeries);
        }
        return series;
    }

    private JSONObject reportPeriodJson(ReportPeriod period) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("from", period.fromDate);
        body.put("toExclusive", period.toDateExclusive);
        body.put("fromInclusiveAt", period.fromInclusive);
        body.put("toExclusiveAt", period.toExclusive);
        body.put("timeZone", period.timeZoneId);
        return body;
    }

    private Response openNativeBackupAction(String action) throws JSONException {
        Intent intent = new Intent(appContext, MainActivity.class);
        intent.setAction(action);
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK |
                Intent.FLAG_ACTIVITY_CLEAR_TOP |
                Intent.FLAG_ACTIVITY_SINGLE_TOP);
        appContext.startActivity(intent);
        JSONObject body = new JSONObject();
        body.put("openedOnDevice", true);
        return json(Response.Status.OK, body);
    }

    private Response runBackupNow() throws IOException, JSONException {
        BackupResult result = databaseBackupManager.backupToConfiguredDestinations();
        JSONObject body = new JSONObject();
        body.put("fileName", result.fileName);
        body.put("createdAt", result.createdAt);
        body.put("sizeBytes", result.sizeBytes);
        body.put("localSaved", result.localSaved);
        body.put("cloudSaved", result.cloudSaved);
        body.put("sha256", nullableJson(result.sha256));
        return json(Response.Status.OK, body);
    }

    private Response forgetBackupFolder() throws JSONException {
        android.net.Uri folder = backupPreferences.getFolderUri();
        if (folder != null) {
            try {
                appContext.getContentResolver().releasePersistableUriPermission(folder,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION |
                                Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            } catch (SecurityException ignored) {
            }
        }
        backupPreferences.clearFolder();
        BackupScheduler.scheduleIfConfigured(appContext);
        JSONObject body = new JSONObject();
        body.put("configured", databaseBackupManager.isConfigured());
        body.put("localConfigured", false);
        body.put("cloudConfigured", databaseBackupManager.isCloudConfigured());
        return json(Response.Status.OK, body);
    }

    private Response decodeQrImage(IHTTPSession session)
            throws IOException, ResponseException, JSONException {
        String contentLength = session.getHeaders().get("content-length");
        if (contentLength != null) {
            try {
                if (Long.parseLong(contentLength) > MAX_IMAGE_BYTES) {
                    return jsonError(Response.Status.BAD_REQUEST,
                            "A imagem deve ter no máximo 12 MB");
                }
            } catch (NumberFormatException ignored) {
                throw new IllegalArgumentException("Tamanho de imagem inválido");
            }
        }
        Map<String, String> files = new HashMap<String, String>();
        session.parseBody(files);
        String imagePath = files.get("image");
        if (imagePath == null) throw new IllegalArgumentException("Imagem do QR Code ausente");
        if (new File(imagePath).length() > MAX_IMAGE_BYTES) {
            throw new IllegalArgumentException("A imagem deve ter no máximo 12 MB");
        }
        String qrContent = qrImageDecoder.decode(imagePath);
        NfceSpQrCode qrCode = NfceSpQrCode.parse(qrContent);
        JSONObject body = new JSONObject();
        body.put("qrContent", qrCode.url);
        body.put("accessKey", qrCode.accessKey);
        return json(Response.Status.OK, body);
    }

    private Response uploadProductImage(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        String contentLength = session.getHeaders().get("content-length");
        if (contentLength != null) {
            try {
                if (Long.parseLong(contentLength) > ProductImageService.MAX_UPLOAD_BYTES) {
                    return jsonError(Response.Status.BAD_REQUEST,
                            "A imagem deve ter no máximo 12 MB");
                }
            } catch (NumberFormatException ignored) {
                throw new IllegalArgumentException("Tamanho de imagem inválido");
            }
        }
        Map<String, String> files = new HashMap<String, String>();
        session.parseBody(files);
        String imagePath = files.get("image");
        if (imagePath == null) throw new IllegalArgumentException("Imagem do produto ausente");
        File uploaded = new File(imagePath);
        if (uploaded.length() > ProductImageService.MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException("A imagem deve ter no máximo 12 MB");
        }
        productImageService.save(productId, uploaded);
        return productDetails(productId);
    }

    private Response removeProductImage(long productId) throws JSONException {
        productImageService.remove(productId);
        return productDetails(productId);
    }

    private Response importNfce(IHTTPSession session)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        String qrContent = session.getParms().get("qrContent");
        NfceImportResult result = nfceImportService.importFromQrCode(qrContent);
        JSONObject body = new JSONObject();
        body.put("purchaseId", result.purchaseId < 0 ? JSONObject.NULL : result.purchaseId);
        body.put("duplicate", result.duplicate);
        body.put("accessKey", result.accessKey);
        body.put("merchantName", result.merchantName == null ? JSONObject.NULL :
                result.merchantName);
        body.put("itemCount", result.itemCount);
        body.put("linkedItemCount", result.linkedItemCount);
        body.put("totalCents", result.totalCents);
        body.put("discountCents", result.discountCents);
        return json(Response.Status.OK, body);
    }

    private Response health() throws JSONException {
        JSONObject body = new JSONObject();
        body.put("status", "ok");
        body.put("port", PORT);
        return json(Response.Status.OK, body);
    }

    private Response dashboard() throws JSONException {
        DashboardSummary summary = dashboardService.getOpenListSummary();
        JSONObject list = new JSONObject();
        list.put("id", summary.listId);
        list.put("openedAt", summary.openedAt);
        list.put("storeName", summary.storeName == null ? JSONObject.NULL : summary.storeName);
        list.put("itemCount", summary.itemCount);
        list.put("totalCents", summary.totalCents);

        JSONArray recent = new JSONArray();
        for (CartItem item : summary.recentItems) {
            JSONObject jsonItem = new JSONObject();
            jsonItem.put("barcode", item.barcode);
            jsonItem.put("name", item.name);
            jsonItem.put("quantity", item.quantity);
            jsonItem.put("unitPriceCents", item.priceCents);
            jsonItem.put("subtotalCents", item.priceCents * item.quantity);
            jsonItem.put("imageUrl", item.productId == null || item.imagePath == null ||
                    item.imagePath.trim().length() == 0 ? JSONObject.NULL :
                    "/api/v1/products/" + item.productId + "/image");
            jsonItem.put("lastAddedAt", item.lastAddedAt);
            recent.put(jsonItem);
        }

        JSONObject body = new JSONObject();
        body.put("list", list);
        body.put("recentItems", recent);
        body.put("generatedAt", System.currentTimeMillis());
        return json(Response.Status.OK, body);
    }

    private Response purchases(IHTTPSession session) throws JSONException {
        int limit = queryInteger(session, "limit", PurchaseHistoryService.DEFAULT_LIMIT);
        int offset = queryInteger(session, "offset", 0);
        String archivedParameter = session.getParms().get("archived");
        if (archivedParameter != null && !"true".equals(archivedParameter) &&
                !"false".equals(archivedParameter)) {
            throw new IllegalArgumentException("Filtro de arquivamento inválido");
        }
        boolean archived = "true".equals(archivedParameter);
        PurchaseHistoryPage page = purchaseHistoryService.getPage(archived, limit, offset);
        JSONArray purchases = new JSONArray();
        for (PurchaseSummary purchase : page.purchases) {
            JSONObject item = new JSONObject();
            item.put("id", purchase.id);
            item.put("accessKey", purchase.accessKey);
            item.put("merchantCnpj", purchase.merchantCnpj);
            item.put("merchantName", purchase.merchantName == null ? JSONObject.NULL :
                    purchase.merchantName);
            item.put("issuedAt", purchase.issuedAt == null ? JSONObject.NULL :
                    purchase.issuedAt);
            item.put("totalCents", purchase.totalCents == null ? JSONObject.NULL :
                    purchase.totalCents);
            item.put("discountCents", purchase.discountCents);
            item.put("createdAt", purchase.createdAt);
            item.put("archivedAt", purchase.archivedAt == null ? JSONObject.NULL :
                    purchase.archivedAt);
            item.put("itemCount", purchase.itemCount);
            item.put("unlinkedItemCount", purchase.unlinkedItemCount);
            purchases.put(item);
        }
        JSONObject body = new JSONObject();
        body.put("purchases", purchases);
        body.put("limit", page.limit);
        body.put("offset", page.offset);
        body.put("totalCount", page.totalCount);
        body.put("hasMore", page.hasMore());
        body.put("archived", archived);
        return json(Response.Status.OK, body);
    }

    private Response purchaseDetails(long purchaseId) throws JSONException {
        PurchaseDetails purchase = purchaseHistoryService.getDetails(purchaseId);
        if (purchase == null) {
            return jsonError(Response.Status.NOT_FOUND, "Compra não encontrada");
        }
        return json(Response.Status.OK, purchaseJson(purchase));
    }

    private Response setPurchaseArchived(long purchaseId, boolean archived)
            throws JSONException {
        PurchaseDetails purchase = archived ? purchaseHistoryService.archive(purchaseId) :
                purchaseHistoryService.restore(purchaseId);
        if (purchase == null) {
            return jsonError(Response.Status.NOT_FOUND, "Compra não encontrada");
        }
        return json(Response.Status.OK, purchaseJson(purchase));
    }

    private JSONObject purchaseJson(PurchaseDetails purchase) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("id", purchase.id);
        body.put("accessKey", purchase.accessKey);
        body.put("receiptNumber", nullableJson(NfceAccessKeyInfo.receiptNumber(
                purchase.accessKey)));
        body.put("series", nullableJson(NfceAccessKeyInfo.series(purchase.accessKey)));
        body.put("merchantCnpj", purchase.merchantCnpj);
        body.put("merchantName", nullableJson(purchase.merchantName));
        body.put("issuedAt", purchase.issuedAt == null ? JSONObject.NULL : purchase.issuedAt);
        body.put("totalCents", purchase.totalCents == null ? JSONObject.NULL :
                purchase.totalCents);
        body.put("discountCents", purchase.discountCents);
        body.put("createdAt", purchase.createdAt);
        body.put("archivedAt", purchase.archivedAt == null ? JSONObject.NULL :
                purchase.archivedAt);
        body.put("itemCount", purchase.items.size());
        body.put("unlinkedItemCount", purchase.unlinkedItemCount());

        JSONArray items = new JSONArray();
        for (PurchaseItemSnapshot item : purchase.items) {
            JSONObject jsonItem = new JSONObject();
            jsonItem.put("id", item.id);
            jsonItem.put("productId", item.productId == null ? JSONObject.NULL :
                    item.productId);
            jsonItem.put("productName", nullableJson(item.productName));
            jsonItem.put("merchantCode", nullableJson(item.merchantCode));
            jsonItem.put("reportedGtin", nullableJson(item.reportedGtin));
            jsonItem.put("receiptDescription", item.receiptDescription);
            jsonItem.put("quantity", item.quantity);
            jsonItem.put("unit", item.unit);
            jsonItem.put("unitPriceCents", item.unitPriceCents);
            jsonItem.put("discountCents", item.discountCents);
            jsonItem.put("totalCents", item.totalCents);
            items.put(jsonItem);
        }
        body.put("items", items);
        return body;
    }

    private Response productDetails(long productId) throws JSONException {
        ProductDetails product = productDetailsService.getDetails(productId);
        if (product == null) {
            return jsonError(Response.Status.NOT_FOUND, "Produto não encontrado");
        }
        JSONObject body = new JSONObject();
        body.put("id", product.id);
        body.put("name", product.name);
        body.put("plannedPriceCents", product.plannedPriceCents);
        body.put("brand", nullableJson(product.brand));
        body.put("category", nullableJson(product.category));
        body.put("categoryId", product.categoryId == null ? JSONObject.NULL :
                product.categoryId);
        body.put("unit", product.unit);
        body.put("createdAt", product.createdAt);
        body.put("updatedAt", product.updatedAt);
        body.put("imageUrl", product.imagePath == null ? JSONObject.NULL :
                "/api/v1/products/" + product.id + "/image?v=" + product.updatedAt);
        body.put("imageSource", nullableJson(product.imageSource));
        body.put("imageSourceUrl", nullableJson(product.imageSourceUrl));
        body.put("imageUpdatedAt", nullableJson(product.imageUpdatedAt));
        ProductDeletionImpact deletionImpact =
                productDetailsService.getDeletionImpact(product.id);
        body.put("deletionImpact", deletionImpactJson(deletionImpact));

        JSONArray gtins = new JSONArray();
        for (String gtin : product.gtins) gtins.put(gtin);
        body.put("gtins", gtins);
        body.put("primaryGtin", nullableJson(product.primaryGtin));
        JSONArray localCodes = new JSONArray();
        for (String code : product.localCodes) localCodes.put(code);
        body.put("localCodes", localCodes);

        JSONArray merchantCodes = new JSONArray();
        for (MerchantCodeAssociation association : product.merchantCodes) {
            JSONObject code = new JSONObject();
            code.put("merchantId", association.merchantId);
            code.put("merchantCnpj", association.merchantCnpj);
            code.put("merchantName", nullableJson(association.merchantName));
            code.put("merchantCode", association.merchantCode);
            code.put("confirmedAt", association.confirmedAt);
            merchantCodes.put(code);
        }
        body.put("merchantCodes", merchantCodes);

        JSONArray occurrences = new JSONArray();
        for (ProductPurchaseOccurrence occurrence : product.purchaseOccurrences) {
            JSONObject item = new JSONObject();
            item.put("purchaseItemId", occurrence.purchaseItemId);
            item.put("purchaseId", occurrence.purchaseId);
            item.put("issuedAt", occurrence.issuedAt == null ? JSONObject.NULL :
                    occurrence.issuedAt);
            item.put("importedAt", occurrence.importedAt);
            item.put("merchantCnpj", occurrence.merchantCnpj);
            item.put("merchantName", nullableJson(occurrence.merchantName));
            item.put("receiptDescription", occurrence.receiptDescription);
            item.put("quantity", occurrence.quantity);
            item.put("unit", occurrence.unit);
            item.put("unitPriceCents", occurrence.unitPriceCents);
            item.put("discountCents", occurrence.discountCents);
            item.put("totalCents", occurrence.totalCents);
            occurrences.put(item);
        }
        body.put("purchaseOccurrences", occurrences);
        return json(Response.Status.OK, body);
    }

    private JSONObject deletionImpactJson(ProductDeletionImpact impact)
            throws JSONException {
        JSONObject body = new JSONObject();
        body.put("trackedCreationOrigin", impact.hasTrackedCreationOrigin());
        body.put("sourcePurchaseItemId", impact.sourcePurchaseItemId == null ?
                JSONObject.NULL : impact.sourcePurchaseItemId);
        body.put("linkedPurchaseItemCount", impact.linkedPurchaseItemCount);
        body.put("purchaseCount", impact.purchaseCount);
        body.put("gtinCount", impact.gtinCount);
        body.put("localCodeCount", impact.localCodeCount);
        body.put("merchantCodeCount", impact.merchantCodeCount);
        body.put("categoryCount", impact.categoryCount);
        body.put("hasImage", impact.hasImage());
        return body;
    }

    private Response productImage(long productId) throws IOException {
        ProductImageData stored = productImageService.getStoredImage(productId);
        if (stored != null && stored.data != null && stored.data.length > 0) {
            Response response = newChunkedResponse(Response.Status.OK, stored.mimeType,
                    new ByteArrayInputStream(stored.data));
            response.addHeader("Cache-Control", "no-store");
            return response;
        }
        String relativePath = productDetailsService.getImagePath(productId);
        if (!ProductDetailsService.isSafeImagePath(relativePath)) {
            return text(Response.Status.NOT_FOUND, "Imagem não encontrada");
        }
        File baseDirectory = appContext.getFilesDir();
        File image = new File(baseDirectory, relativePath);
        String basePath = baseDirectory.getCanonicalPath() + File.separator;
        if (!image.getCanonicalPath().startsWith(basePath) || !image.isFile()) {
            return text(Response.Status.NOT_FOUND, "Imagem não encontrada");
        }
        String lowerPath = relativePath.toLowerCase();
        String mimeType = lowerPath.endsWith(".png") ? "image/png" :
                lowerPath.endsWith(".webp") ? "image/webp" : "image/jpeg";
        Response response = newChunkedResponse(Response.Status.OK, mimeType,
                new FileInputStream(image));
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    private Response pendingItems(IHTTPSession session) throws JSONException {
        int limit = queryInteger(session, "limit", PendingAssociationService.DEFAULT_LIMIT);
        int offset = queryInteger(session, "offset", 0);
        PendingAssociationPage page = pendingAssociationService.getPage(
                session.getParms().get("q"), session.getParms().get("scope"),
                limit, offset);
        JSONArray items = new JSONArray();
        for (PendingPurchaseItem item : page.items) {
            JSONObject jsonItem = new JSONObject();
            jsonItem.put("id", item.id);
            jsonItem.put("purchaseId", item.purchaseId);
            jsonItem.put("accessKey", item.accessKey);
            jsonItem.put("merchantCnpj", item.merchantCnpj);
            jsonItem.put("merchantName", nullableJson(item.merchantName));
            jsonItem.put("issuedAt", item.issuedAt == null ? JSONObject.NULL :
                    item.issuedAt);
            jsonItem.put("importedAt", item.importedAt);
            jsonItem.put("merchantCode", nullableJson(item.merchantCode));
            jsonItem.put("reportedGtin", nullableJson(item.reportedGtin));
            jsonItem.put("receiptDescription", item.receiptDescription);
            jsonItem.put("quantity", item.quantity);
            jsonItem.put("unit", item.unit);
            jsonItem.put("unitPriceCents", item.unitPriceCents);
            jsonItem.put("discountCents", item.discountCents);
            jsonItem.put("totalCents", item.totalCents);
            jsonItem.put("productId", item.productId == null ? JSONObject.NULL :
                    item.productId);
            jsonItem.put("productName", nullableJson(item.productName));
            jsonItem.put("categoryId", item.categoryId == null ? JSONObject.NULL :
                    item.categoryId);
            jsonItem.put("categoryName", nullableJson(item.categoryName));
            items.put(jsonItem);
        }
        JSONObject body = new JSONObject();
        body.put("items", items);
        body.put("limit", page.limit);
        body.put("offset", page.offset);
        body.put("totalCount", page.totalCount);
        body.put("scope", page.scope);
        body.put("hasMore", page.hasMore());
        return json(Response.Status.OK, body);
    }

    private Response searchProducts(IHTTPSession session) throws JSONException {
        int limit = queryInteger(session, "limit", 10);
        String query = session.getParms().get("q");
        JSONArray products = new JSONArray();
        boolean onlyUnassigned = "1".equals(session.getParms().get("unassigned"));
        for (Product product : onlyUnassigned ?
                pendingAssociationService.searchUnassignedProducts(query, limit) :
                pendingAssociationService.searchProducts(query, limit)) {
            JSONObject item = new JSONObject();
            item.put("id", product.id);
            item.put("primaryCode", nullableJson(product.barcode));
            item.put("name", product.name);
            item.put("plannedPriceCents", product.priceCents);
            item.put("brand", nullableJson(product.brand));
            item.put("category", nullableJson(product.category));
            item.put("unit", product.unit);
            products.put(item);
        }
        JSONObject body = new JSONObject();
        body.put("products", products);
        JSONArray pendingItems = new JSONArray();
        if ("1".equals(session.getParms().get("includePending"))) {
            for (PendingPurchaseItem pending :
                    pendingAssociationService.searchPendingCandidates(query, limit)) {
                JSONObject item = new JSONObject();
                item.put("id", pending.id);
                item.put("purchaseId", pending.purchaseId);
                item.put("merchantCnpj", pending.merchantCnpj);
                item.put("merchantName", nullableJson(pending.merchantName));
                item.put("merchantCode", nullableJson(pending.merchantCode));
                item.put("reportedGtin", nullableJson(pending.reportedGtin));
                item.put("receiptDescription", pending.receiptDescription);
                item.put("unit", pending.unit);
                item.put("unitPriceCents", pending.unitPriceCents);
                item.put("issuedAt", pending.issuedAt == null ? JSONObject.NULL :
                        pending.issuedAt);
                pendingItems.put(item);
            }
        }
        body.put("pendingItems", pendingItems);
        return json(Response.Status.OK, body);
    }

    private Response productCatalog(IHTTPSession session) throws JSONException {
        int limit = queryInteger(session, "limit", ProductCatalogService.DEFAULT_LIMIT);
        int offset = queryInteger(session, "offset", 0);
        ProductCatalogPage page = productCatalogService.getPage(
                session.getParms().get("query"),
                session.getParms().get("filter"),
                limit, offset);
        JSONArray products = new JSONArray();
        for (ProductCatalogItem product : page.products) {
            JSONObject item = new JSONObject();
            item.put("id", product.id);
            item.put("name", product.name);
            item.put("plannedPriceCents", product.plannedPriceCents);
            item.put("brand", nullableJson(product.brand));
            item.put("category", nullableJson(product.category));
            item.put("categoryId", product.categoryId == null ?
                    JSONObject.NULL : product.categoryId);
            item.put("unit", product.unit);
            item.put("hasImage", product.hasImage);
            item.put("imageUrl", product.hasImage ?
                    "/api/v1/products/" + product.id + "/image?v=" +
                            System.currentTimeMillis() : JSONObject.NULL);
            item.put("primaryGtin", nullableJson(product.primaryGtin));
            item.put("gtinCount", product.gtinCount);
            item.put("merchantCodeCount", product.merchantCodeCount);
            item.put("purchaseOccurrenceCount", product.purchaseOccurrenceCount);
            item.put("incomplete", product.incomplete);
            products.put(item);
        }
        JSONObject body = new JSONObject();
        body.put("products", products);
        body.put("limit", page.limit);
        body.put("offset", page.offset);
        body.put("totalCount", page.totalCount);
        body.put("hasMore", page.hasMore());
        return json(Response.Status.OK, body);
    }

    private Response shoppingItems() throws JSONException {
        JSONArray items = new JSONArray();
        int printableCount = 0;
        for (ShoppingItem item : shoppingItemService.listAll()) {
            items.put(shoppingItemJson(item));
            if (item.active && item.printable) printableCount++;
        }
        JSONObject body = new JSONObject();
        body.put("items", items);
        body.put("categories", items);
        body.put("activeCount", printableCount);
        body.put("printableCount", printableCount);
        body.put("maximumActiveItems", ShoppingItemCode.MAX_PRINTED_ITEMS);
        return json(Response.Status.OK, body);
    }

    private Response searchCategories(IHTTPSession session) throws JSONException {
        String query = session.getParms().get("q");
        int limit = Math.max(1, Math.min(queryInteger(session, "limit", 12), 50));
        JSONArray categories = new JSONArray();
        for (ShoppingItem item : shoppingItemService.search(query, limit)) {
            JSONObject category = new JSONObject();
            category.put("id", item.id);
            category.put("name", item.name);
            category.put("internalCode", item.printable ?
                    item.internalCode : JSONObject.NULL);
            category.put("printable", item.printable);
            category.put("unit", item.unit);
            category.put("productCount", item.products.size());
            category.put("historicalPriceCount", item.historicalPriceCount);
            categories.put(category);
        }
        JSONObject body = new JSONObject();
        body.put("categories", categories);
        return json(Response.Status.OK, body);
    }

    private JSONObject shoppingItemJson(ShoppingItem item) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("id", item.id);
        body.put("internalCode", item.internalCode);
        body.put("name", item.name);
        body.put("plannedPriceCents", item.priceCents);
        body.put("referencePriceCents", item.referencePriceCents);
        body.put("manualPriceCents", item.manualPriceCents == null ? JSONObject.NULL :
                item.manualPriceCents);
        body.put("priceSource", item.priceSource);
        body.put("brand", nullableJson(item.brand));
        body.put("category", nullableJson(item.category));
        body.put("unit", item.unit);
        body.put("displayOrder", item.displayOrder);
        body.put("active", item.active);
        body.put("printable", item.printable);
        body.put("primaryProductId", item.primaryProductId == null ? JSONObject.NULL :
                item.primaryProductId);
        body.put("averagePaidPriceCents", item.averagePaidPriceCents == null ?
                JSONObject.NULL : item.averagePaidPriceCents);
        body.put("historicalPriceCount", item.historicalPriceCount);
        body.put("imageUrl", item.primaryProductId == null ? JSONObject.NULL :
                "/api/v1/products/" + item.primaryProductId + "/image?v=" +
                        System.currentTimeMillis());
        JSONArray products = new JSONArray();
        for (Product product : item.products) {
            JSONObject linked = new JSONObject();
            linked.put("id", product.id);
            linked.put("primaryCode", nullableJson(product.barcode));
            linked.put("name", product.name);
            linked.put("brand", nullableJson(product.brand));
            linked.put("category", nullableJson(product.category));
            linked.put("unit", product.unit);
            JSONArray sources = new JSONArray();
            for (ProductPurchaseSource source : product.purchaseSources) {
                JSONObject purchaseSource = new JSONObject();
                purchaseSource.put("merchantId", source.merchantId);
                purchaseSource.put("merchantCnpj", source.merchantCnpj);
                purchaseSource.put("merchantName", nullableJson(source.merchantName));
                purchaseSource.put("merchantCode", nullableJson(source.merchantCode));
                purchaseSource.put("receiptDescription", source.receiptDescription);
                purchaseSource.put("occurrenceCount", source.occurrenceCount);
                sources.put(purchaseSource);
            }
            linked.put("purchaseSources", sources);
            products.put(linked);
        }
        body.put("products", products);
        return body;
    }

    private Response createShoppingItem(IHTTPSession session)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        ShoppingItem item = shoppingItemService.create(
                session.getParms().get("name"),
                session.getParms().get("unit"),
                formOptionalNonNegativeLong(
                        session, "manualPriceCents", "Preço manual inválido"),
                formBoolean(session, "printable", true));
        return json(Response.Status.OK, shoppingItemJson(item));
    }

    private Response updateShoppingItem(IHTTPSession session, long itemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        ShoppingItem item = shoppingItemService.update(
                itemId,
                session.getParms().get("name"),
                session.getParms().get("unit"),
                formOptionalNonNegativeLong(
                        session, "manualPriceCents", "Preço manual inválido"),
                formBoolean(session, "printable", true));
        return json(Response.Status.OK, shoppingItemJson(item));
    }

    private Response associateShoppingItemProduct(IHTTPSession session, long itemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        ShoppingItem item = shoppingItemService.associate(
                itemId, formPositiveLong(session, "productId", "Produto inválido"));
        return json(Response.Status.OK, shoppingItemJson(item));
    }

    private Response removeShoppingItemProduct(IHTTPSession session, long itemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        ShoppingItem item = shoppingItemService.removeAssociation(
                itemId, formPositiveLong(session, "productId", "Produto inválido"));
        return json(Response.Status.OK, shoppingItemJson(item));
    }

    private Response setPrimaryShoppingItemProduct(IHTTPSession session, long itemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        ShoppingItem item = shoppingItemService.setPrimaryProduct(
                itemId, formPositiveLong(session, "productId", "Produto inválido"));
        return json(Response.Status.OK, shoppingItemJson(item));
    }

    private Response updateShoppingItemProductUnits(IHTTPSession session, long itemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        ShoppingItem item = shoppingItemService.updateProductUnits(
                itemId,
                formPositiveLongList(session, "productIds", "Produtos inv\u00e1lidos"),
                session.getParms().get("unit"));
        return json(Response.Status.OK, shoppingItemJson(item));
    }

    private Response createPendingProductForShoppingItem(
            IHTTPSession session, long shoppingItemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        long pendingItemId = formPositiveLong(
                session, "pendingItemId", "Item importado inválido");
        AssociationResult result =
                pendingAssociationService.createProductAndAssociateShoppingItem(
                        pendingItemId, shoppingItemId,
                        session.getParms().get("name"),
                        session.getParms().get("brand"),
                        session.getParms().get("unit"));
        JSONObject body = shoppingItemJson(shoppingItemService.get(shoppingItemId));
        body.put("createdProductId", result.productId);
        body.put("linkedReceiptItemCount", result.linkedItemCount);
        return json(Response.Status.OK, body);
    }

    private Response createProduct(IHTTPSession session)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        Product product = productCatalogService.create(
                session.getParms().get("name"),
                session.getParms().get("brand"),
                formOptionalPositiveLong(session, "categoryId", "Categoria inválida"),
                session.getParms().get("unit"),
                formNonNegativeLong(session, "plannedPriceCents", "Preço inválido"),
                session.getParms().get("gtin"));
        return productMutationResult(product, true);
    }

    private Response addProductGtin(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        return productGtinResult(productDetailsService.addGtin(
                productId, session.getParms().get("gtin")));
    }

    private Response setPrimaryProductGtin(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        return productGtinResult(productDetailsService.setPrimaryGtin(
                productId, session.getParms().get("gtin")));
    }

    private Response removeProductGtin(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        return productGtinResult(productDetailsService.removeGtin(
                productId, session.getParms().get("gtin")));
    }

    private Response productGtinResult(ProductDetails product) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("productId", product.id);
        body.put("primaryGtin", nullableJson(product.primaryGtin));
        JSONArray gtins = new JSONArray();
        for (String gtin : product.gtins) gtins.put(gtin);
        body.put("gtins", gtins);
        return json(Response.Status.OK, body);
    }

    private Response updateProduct(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        Product product = productCatalogService.update(
                productId,
                session.getParms().get("name"),
                session.getParms().get("brand"),
                formOptionalPositiveLong(session, "categoryId", "Categoria inválida"),
                session.getParms().get("unit"),
                formNonNegativeLong(session, "plannedPriceCents", "Preço inválido"));
        return productMutationResult(product, false);
    }

    private Response updateProductUnit(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        Product product = productCatalogService.updateUnit(
                productId, session.getParms().get("unit"));
        JSONObject body = new JSONObject();
        body.put("id", product.id);
        body.put("name", product.name);
        body.put("unit", product.unit);
        return json(Response.Status.OK, body);
    }

    private Response deleteProductAndReleaseItems(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        long confirmedProductId = formPositiveLong(
                session, "confirmProductId", "Confirmação do produto inválida");
        if (confirmedProductId != productId) {
            throw new IllegalArgumentException("Confirmação não corresponde ao produto");
        }
        ProductDeletionImpact impact =
                productDetailsService.deleteProductAndReleaseItems(productId);
        productImageService.removeDeletedProductFile(impact.imagePath);
        JSONObject body = deletionImpactJson(impact);
        body.put("deleted", true);
        body.put("productId", impact.productId);
        body.put("productName", impact.productName);
        body.put("releasedItemCount", impact.linkedPurchaseItemCount);
        body.put("preservedPurchaseCount", impact.purchaseCount);
        return json(Response.Status.OK, body);
    }

    private Response releaseProductPurchaseSource(IHTTPSession session, long productId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        long confirmedProductId = formPositiveLong(
                session, "confirmProductId", "Confirmação do produto inválida");
        if (confirmedProductId != productId) {
            throw new IllegalArgumentException(
                    "Confirmação não corresponde ao produto");
        }
        ProductSourceReleaseResult result =
                productDetailsService.releasePurchaseSource(
                        productId,
                        formPositiveLong(session, "merchantId",
                                "Estabelecimento inválido"),
                        session.getParms().get("merchantCode"));
        JSONObject body = new JSONObject();
        body.put("released", true);
        body.put("productId", result.productId);
        body.put("merchantId", result.merchantId);
        body.put("merchantCode", result.merchantCode);
        body.put("releasedItemCount", result.releasedItemCount);
        body.put("preservedPurchaseCount", result.preservedPurchaseCount);
        return json(Response.Status.OK, body);
    }

    private Response productMutationResult(Product product, boolean created)
            throws JSONException {
        JSONObject body = new JSONObject();
        body.put("id", product.id);
        body.put("name", product.name);
        body.put("created", created);
        return json(Response.Status.OK, body);
    }

    private Response associatePendingItem(IHTTPSession session, long itemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        long productId = formPositiveLong(session, "productId", "Produto inválido");
        return associationResult(pendingAssociationService.associate(itemId, productId));
    }

    private Response createProductForPendingItem(IHTTPSession session, long itemId)
            throws IOException, ResponseException, JSONException {
        session.parseBody(new HashMap<String, String>());
        AssociationResult result = pendingAssociationService.createProductAndAssociate(
                itemId,
                session.getParms().get("name"),
                session.getParms().get("brand"),
                formOptionalPositiveLong(session, "categoryId", "Categoria inválida"),
                session.getParms().get("unit"));
        return associationResult(result);
    }

    private Response associationResult(AssociationResult result) throws JSONException {
        JSONObject body = new JSONObject();
        body.put("productId", result.productId);
        body.put("productName", result.productName);
        body.put("linkedItemCount", result.linkedItemCount);
        body.put("createdProduct", result.createdProduct);
        return json(Response.Status.OK, body);
    }

    private long formPositiveLong(IHTTPSession session, String name, String message) {
        String value = session.getParms().get(name);
        try {
            long parsed = Long.parseLong(value == null ? "" : value);
            if (parsed <= 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(message, error);
        }
    }

    private Long formOptionalPositiveLong(IHTTPSession session, String name,
                                          String message) {
        String value = session.getParms().get(name);
        if (value == null || value.trim().length() == 0) return null;
        try {
            long parsed = Long.parseLong(value.trim());
            if (parsed <= 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(message, error);
        }
    }

    private Long formOptionalNonNegativeLong(IHTTPSession session, String name,
                                             String message) {
        String value = session.getParms().get(name);
        if (value == null || value.trim().length() == 0) return null;
        try {
            long parsed = Long.parseLong(value.trim());
            if (parsed < 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(message, error);
        }
    }

    private List<Long> formPositiveLongList(IHTTPSession session, String name,
                                            String message) {
        String value = session.getParms().get(name);
        List<Long> result = new ArrayList<Long>();
        if (value == null || value.trim().length() == 0) {
            throw new IllegalArgumentException(message);
        }
        String[] parts = value.split(",");
        if (parts.length > 100) throw new IllegalArgumentException(message);
        try {
            for (String part : parts) {
                long parsed = Long.parseLong(part.trim());
                if (parsed <= 0) throw new NumberFormatException();
                if (!result.contains(parsed)) result.add(parsed);
            }
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(message, error);
        }
        if (result.isEmpty()) throw new IllegalArgumentException(message);
        return result;
    }

    private boolean formBoolean(IHTTPSession session, String name, boolean defaultValue) {
        String value = session.getParms().get(name);
        if (value == null || value.trim().length() == 0) return defaultValue;
        return "1".equals(value) || "true".equalsIgnoreCase(value) ||
                "on".equalsIgnoreCase(value);
    }

    private long formNonNegativeLong(IHTTPSession session, String name, String message) {
        String value = session.getParms().get(name);
        try {
            long parsed = Long.parseLong(value == null ? "" : value);
            if (parsed < 0) throw new NumberFormatException();
            return parsed;
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException(message, error);
        }
    }

    private Object nullableJson(String value) {
        return value == null ? JSONObject.NULL : value;
    }

    private Long pathIdentifier(String uri, String prefix) {
        if (!uri.startsWith(prefix)) return null;
        String value = uri.substring(prefix.length());
        if (value.length() == 0 || value.indexOf('/') >= 0) return null;
        try {
            long id = Long.parseLong(value);
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private Long suffixedPathIdentifier(String uri, String prefix, String suffix) {
        if (!uri.startsWith(prefix) || !uri.endsWith(suffix)) return null;
        String value = uri.substring(prefix.length(), uri.length() - suffix.length());
        if (value.length() == 0 || value.indexOf('/') >= 0) return null;
        try {
            long id = Long.parseLong(value);
            return id > 0 ? id : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    private int queryInteger(IHTTPSession session, String name, int defaultValue) {
        String value = session.getParms().get(name);
        if (value == null || value.trim().length() == 0) return defaultValue;
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException error) {
            throw new IllegalArgumentException("Parâmetro " + name + " inválido", error);
        }
    }

    private Response asset(String path, String mimeType, boolean cacheable) throws IOException {
        InputStream input = appContext.getAssets().open(path);
        Response response = newChunkedResponse(Response.Status.OK, mimeType, input);
        response.addHeader("Cache-Control", cacheable ? "public, max-age=3600" : "no-store");
        return response;
    }

    private Response json(Response.Status status, JSONObject body) {
        Response response = newFixedLengthResponse(status, "application/json; charset=utf-8",
                body.toString());
        response.addHeader("Cache-Control", "no-store");
        return response;
    }

    private Response jsonError(Response.Status status, String message) {
        try {
            JSONObject body = new JSONObject();
            body.put("error", message);
            return json(status, body);
        } catch (JSONException ignored) {
            return text(status, message);
        }
    }

    private Response text(Response.Status status, String message) {
        return newFixedLengthResponse(status, "text/plain; charset=utf-8", message);
    }

    private Response secure(Response response) {
        response.addHeader("Strict-Transport-Security", "max-age=31536000");
        response.addHeader("X-Content-Type-Options", "nosniff");
        response.addHeader("Referrer-Policy", "no-referrer");
        response.addHeader("X-Frame-Options", "DENY");
        response.addHeader("Content-Security-Policy",
                "default-src 'self'; script-src 'self'; style-src 'self'; " +
                        "img-src 'self' data: blob:; form-action 'self'; frame-ancestors 'none'");
        return response;
    }
}
