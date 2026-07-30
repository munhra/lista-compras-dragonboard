package br.com.dragonboard.listacompras.server;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import br.com.dragonboard.listacompras.AppContainer;
import br.com.dragonboard.listacompras.ShoppingApplication;

import fi.iki.elonen.NanoHTTPD;

import java.io.IOException;

public final class LocalHttpServerService extends Service {
    private static final String TAG = "LocalHttpServer";
    private LocalHttpServer server;
    private AppContainer container;

    @Override public void onCreate() {
        super.onCreate();
        container = ShoppingApplication.container(this);
        startServerIfNeeded();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startServerIfNeeded();
        return START_STICKY;
    }

    private void startServerIfNeeded() {
        if (server != null && server.isAlive()) return;
        server = new LocalHttpServer(this, container.dashboardService,
                container.productDetailsService, container.productImageService,
                container.productCatalogService,
                container.shoppingItemService,
                container.pendingAssociationService, container.purchaseHistoryService,
                container.reportingService,
                container.nfceImportService, container.qrImageDecoder,
                container.backupPreferences, container.databaseBackupManager);
        try {
            server.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false);
            container.serverStatus.markRunning();
            Log.i(TAG, "Painel local iniciado na porta " + LocalHttpServer.PORT);
        } catch (IOException error) {
            container.serverStatus.markError(error.getMessage());
            server = null;
            Log.e(TAG, "Não foi possível iniciar o painel local", error);
        }
    }

    @Override public void onDestroy() {
        if (server != null) server.stop();
        if (container != null) container.serverStatus.markStopped();
        server = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
