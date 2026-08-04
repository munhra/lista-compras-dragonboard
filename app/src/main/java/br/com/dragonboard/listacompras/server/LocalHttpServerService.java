package br.com.dragonboard.listacompras.server;

import android.app.Service;
import android.content.Intent;
import android.os.IBinder;
import android.util.Log;

import br.com.dragonboard.listacompras.AppContainer;
import br.com.dragonboard.listacompras.ShoppingApplication;
import br.com.dragonboard.listacompras.backup.BackupScheduler;

import fi.iki.elonen.NanoHTTPD;

import java.io.IOException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class LocalHttpServerService extends Service {
    private static final String TAG = "LocalHttpServer";
    private static final long CERTIFICATE_CHECK_SECONDS = 30L * 60L;
    private LocalHttpServer httpsServer;
    private HttpRedirectServer httpServer;
    private AppContainer container;
    private HttpsCertificateStore certificateStore;
    private HttpsSettings httpsSettings;
    private ScheduledExecutorService certificateExecutor;

    @Override public void onCreate() {
        super.onCreate();
        container = ShoppingApplication.container(this);
        startServersIfNeeded();
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        startServersIfNeeded();
        return START_STICKY;
    }

    private synchronized void startServersIfNeeded() {
        httpsSettings = container.httpsSettings;
        try {
            if (httpsSettings.importPrivateEnvironmentIfPresent()) {
                Log.i(TAG, "Configuração privada importada e protegida pelo Android Keystore");
            }
        } catch (Exception error) {
            container.serverStatus.markError("Configuração DuckDNS inválida");
            Log.e(TAG, "Não foi possível importar a configuração DuckDNS", error);
        }
        BackupScheduler.scheduleIfConfigured(this);
        startHttpServerIfNeeded();
        if (certificateStore == null) {
            try {
                certificateStore = new HttpsCertificateStore(this);
            } catch (RuntimeException error) {
                container.serverStatus.markError(error.getMessage());
                Log.e(TAG, "Não foi possível preparar o armazenamento HTTPS", error);
                return;
            }
        }
        if (!httpsSettings.isConfigured()) {
            container.serverStatus.markProvisioning("DuckDNS ainda não configurado");
        } else if (certificateStore.hasUsableCertificate(System.currentTimeMillis(),
                httpsSettings.hostname())) {
            startHttpsServer();
        } else {
            container.serverStatus.markProvisioning(null);
        }
        if (certificateExecutor == null) {
            certificateExecutor = Executors.newSingleThreadScheduledExecutor();
            certificateExecutor.scheduleWithFixedDelay(new Runnable() {
                @Override public void run() {
                    ensureCertificate();
                }
            }, 2L, CERTIFICATE_CHECK_SECONDS, TimeUnit.SECONDS);
        }
    }

    private void startHttpServerIfNeeded() {
        if (httpServer != null && httpServer.isAlive()) return;
        httpServer = new HttpRedirectServer(httpsSettings);
        try {
            httpServer.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false);
            Log.i(TAG, "Redirect HTTP iniciado na porta " +
                    HttpsConfiguration.HTTP_PORT);
        } catch (IOException error) {
            httpServer = null;
            container.serverStatus.markError(error.getMessage());
            Log.e(TAG, "Não foi possível iniciar a porta HTTP", error);
        }
    }

    private synchronized void startHttpsServer() {
        if (httpsServer != null && httpsServer.isAlive()) return;
        LocalHttpServer candidate = new LocalHttpServer(this, container.dashboardService,
                container.productDetailsService, container.productImageService,
                container.productCatalogService,
                container.shoppingItemService,
                container.pendingAssociationService, container.purchaseHistoryService,
                container.reportingService,
                container.nfceImportService, container.qrImageDecoder,
                container.backupPreferences, container.databaseBackupManager,
                container.webAuthenticationService);
        try {
            candidate.makeSecure(certificateStore.serverSocketFactory(), null);
            candidate.start(NanoHTTPD.SOCKET_READ_TIMEOUT, false);
            httpsServer = candidate;
            container.serverStatus.markRunning();
            Log.i(TAG, "Painel HTTPS iniciado na porta " + HttpsConfiguration.HTTPS_PORT);
        } catch (Exception error) {
            container.serverStatus.markError(error.getMessage());
            candidate.stop();
            Log.e(TAG, "Não foi possível iniciar o painel HTTPS", error);
        }
    }

    private void ensureCertificate() {
        if (certificateStore == null || httpsSettings == null ||
                !httpsSettings.isConfigured()) return;
        try {
            DuckDnsClient duckDns = new DuckDnsClient(httpsSettings,
                    certificateStore.acmeSocketFactory());
            duckDns.updateIp();
            if (!certificateStore.needsRenewal(System.currentTimeMillis(),
                    httpsSettings.hostname())) return;
            Log.i(TAG, "Iniciando emissão ou renovação ACME DNS-01 para " +
                    httpsSettings.hostname());
            AcmeCertificateClient client = new AcmeCertificateClient(
                    certificateStore, httpsSettings);
            client.issue();
            synchronized (this) {
                if (httpsServer != null) httpsServer.stop();
                httpsServer = null;
                startHttpsServer();
            }
            Log.i(TAG, "Certificado HTTPS emitido ou renovado com sucesso");
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        } catch (Exception error) {
            if (!certificateStore.hasUsableCertificate(System.currentTimeMillis(),
                    httpsSettings.hostname())) {
                container.serverStatus.markProvisioning(error.getMessage());
            }
            Log.e(TAG, "Emissão ou renovação HTTPS pendente", error);
        }
    }

    @Override public void onDestroy() {
        if (certificateExecutor != null) certificateExecutor.shutdownNow();
        if (httpsServer != null) httpsServer.stop();
        if (httpServer != null) httpServer.stop();
        if (container != null) container.serverStatus.markStopped();
        httpsServer = null;
        httpServer = null;
        certificateExecutor = null;
        super.onDestroy();
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }
}
