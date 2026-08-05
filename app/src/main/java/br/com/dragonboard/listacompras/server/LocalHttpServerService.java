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
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

public final class LocalHttpServerService extends Service {
    private static final String TAG = "LocalHttpServer";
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
        long now = System.currentTimeMillis();
        if (!httpsSettings.isConfigured()) {
            container.serverStatus.markProvisioning("DuckDNS ainda não configurado");
        } else if (!HttpsStartupPolicy.hasSynchronizedClock(now)) {
            container.serverStatus.markProvisioning("Aguardando sincronização do relógio");
        } else if (certificateStore.hasUsableCertificate(now,
                httpsSettings.hostname())) {
            startHttpsServer();
        } else {
            container.serverStatus.markProvisioning(null);
        }
        if (certificateExecutor == null) {
            certificateExecutor = Executors.newSingleThreadScheduledExecutor();
            scheduleCertificateCheck(HttpsStartupPolicy.INITIAL_CHECK_SECONDS);
        }
    }

    private synchronized void scheduleCertificateCheck(long delaySeconds) {
        if (certificateExecutor == null || certificateExecutor.isShutdown()) return;
        try {
            certificateExecutor.schedule(new Runnable() {
                @Override public void run() {
                    ensureCertificate();
                    boolean configured = httpsSettings != null && httpsSettings.isConfigured();
                    boolean clockReady = HttpsStartupPolicy.hasSynchronizedClock(
                            System.currentTimeMillis());
                    long nextDelay = HttpsStartupPolicy.nextCheckDelaySeconds(
                            configured, clockReady, isHttpsServerRunning());
                    scheduleCertificateCheck(nextDelay);
                }
            }, delaySeconds, TimeUnit.SECONDS);
        } catch (RejectedExecutionException ignored) {
            // O serviço foi encerrado entre a verificação e o agendamento.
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

    private synchronized boolean isHttpsServerRunning() {
        return httpsServer != null && httpsServer.isAlive();
    }

    private void ensureCertificate() {
        if (certificateStore == null || httpsSettings == null ||
                !httpsSettings.isConfigured()) return;
        long now = System.currentTimeMillis();
        if (!HttpsStartupPolicy.hasSynchronizedClock(now)) {
            if (!isHttpsServerRunning()) {
                container.serverStatus.markProvisioning(
                        "Aguardando sincronização do relógio");
            }
            Log.i(TAG, "Relógio ainda não sincronizado; HTTPS será tentado novamente");
            return;
        }
        try {
            boolean certificateUsable = certificateStore.hasUsableCertificate(
                    now, httpsSettings.hostname());
            if (HttpsStartupPolicy.shouldStartServer(certificateUsable,
                    isHttpsServerRunning())) {
                startHttpsServer();
            }
            DuckDnsClient duckDns = new DuckDnsClient(httpsSettings,
                    certificateStore.acmeSocketFactory());
            duckDns.updateIp();
            if (!certificateStore.needsRenewal(now,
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
