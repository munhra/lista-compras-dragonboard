package br.com.dragonboard.listacompras;

import android.content.Context;

import br.com.dragonboard.listacompras.repository.ProductRepository;
import br.com.dragonboard.listacompras.repository.PendingAssociationRepository;
import br.com.dragonboard.listacompras.repository.PurchaseRepository;
import br.com.dragonboard.listacompras.repository.ReportingRepository;
import br.com.dragonboard.listacompras.repository.ShoppingListRepository;
import br.com.dragonboard.listacompras.repository.ShoppingItemRepository;
import br.com.dragonboard.listacompras.service.DashboardService;
import br.com.dragonboard.listacompras.service.NfceImportService;
import br.com.dragonboard.listacompras.service.PendingAssociationService;
import br.com.dragonboard.listacompras.service.PurchaseHistoryService;
import br.com.dragonboard.listacompras.service.ReportingService;
import br.com.dragonboard.listacompras.service.ProductDetailsService;
import br.com.dragonboard.listacompras.service.ProductImageService;
import br.com.dragonboard.listacompras.service.ProductCatalogService;
import br.com.dragonboard.listacompras.service.ShoppingListService;
import br.com.dragonboard.listacompras.service.ShoppingItemService;
import br.com.dragonboard.listacompras.nfce.NfceSpClient;
import br.com.dragonboard.listacompras.nfce.NfceSpParser;
import br.com.dragonboard.listacompras.nfce.QrImageDecoder;
import br.com.dragonboard.listacompras.backup.BackupPreferences;
import br.com.dragonboard.listacompras.backup.DatabaseBackupManager;
import br.com.dragonboard.listacompras.backup.CloudBackupClient;
import br.com.dragonboard.listacompras.server.WebAuthenticationService;
import br.com.dragonboard.listacompras.server.HttpsSettings;

public final class AppContainer {
    public final ShoppingDb database;
    public final ProductRepository products;
    public final PendingAssociationRepository pendingAssociations;
    public final PurchaseRepository purchases;
    public final ReportingRepository reports;
    public final ShoppingListRepository shoppingLists;
    public final ShoppingItemRepository shoppingItems;
    public final ShoppingListService shoppingListService;
    public final ShoppingItemService shoppingItemService;
    public final DashboardService dashboardService;
    public final ProductDetailsService productDetailsService;
    public final ProductImageService productImageService;
    public final ProductCatalogService productCatalogService;
    public final PendingAssociationService pendingAssociationService;
    public final PurchaseHistoryService purchaseHistoryService;
    public final ReportingService reportingService;
    public final NfceImportService nfceImportService;
    public final QrImageDecoder qrImageDecoder;
    public final ServerStatus serverStatus;
    public final BackupPreferences backupPreferences;
    public final DatabaseBackupManager databaseBackupManager;
    public final CloudBackupClient cloudBackupClient;
    public final WebAuthenticationService webAuthenticationService;
    public final HttpsSettings httpsSettings;

    public AppContainer(Context context) {
        database = new ShoppingDb(context.getApplicationContext());
        products = new ProductRepository(database);
        pendingAssociations = new PendingAssociationRepository(database);
        purchases = new PurchaseRepository(database);
        reports = new ReportingRepository(database);
        shoppingLists = new ShoppingListRepository(database);
        shoppingItems = new ShoppingItemRepository(database);
        shoppingListService = new ShoppingListService(shoppingLists);
        shoppingItemService = new ShoppingItemService(shoppingItems);
        dashboardService = new DashboardService(shoppingLists);
        productDetailsService = new ProductDetailsService(products);
        productImageService = new ProductImageService(context, products);
        productCatalogService = new ProductCatalogService(products);
        pendingAssociationService = new PendingAssociationService(
                pendingAssociations, products);
        purchaseHistoryService = new PurchaseHistoryService(purchases);
        reportingService = new ReportingService(reports);
        nfceImportService = new NfceImportService(new NfceSpClient(new NfceSpParser()),
                products, purchases);
        qrImageDecoder = new QrImageDecoder();
        serverStatus = new ServerStatus();
        httpsSettings = new HttpsSettings(context);
        backupPreferences = new BackupPreferences(context);
        cloudBackupClient = new CloudBackupClient(httpsSettings);
        databaseBackupManager = new DatabaseBackupManager(
                context, database, backupPreferences, cloudBackupClient);
        webAuthenticationService = new WebAuthenticationService(context, httpsSettings);
    }
}
