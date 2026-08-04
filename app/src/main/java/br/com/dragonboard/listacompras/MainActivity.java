package br.com.dragonboard.listacompras;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;
import java.text.SimpleDateFormat;
import java.util.Date;

import br.com.dragonboard.listacompras.backup.BackupPreferences;
import br.com.dragonboard.listacompras.backup.BackupResult;
import br.com.dragonboard.listacompras.backup.BackupScheduler;
import br.com.dragonboard.listacompras.backup.DatabaseBackupManager;
import br.com.dragonboard.listacompras.network.NetworkAddressResolver;
import br.com.dragonboard.listacompras.server.LocalHttpServer;
import br.com.dragonboard.listacompras.server.LocalHttpServerService;
import br.com.dragonboard.listacompras.server.HttpsConfiguration;
import br.com.dragonboard.listacompras.server.HttpsSettings;
import br.com.dragonboard.listacompras.service.ShoppingListService;

public final class MainActivity extends Activity {
    public static final String ACTION_SELECT_BACKUP_FOLDER =
            "br.com.dragonboard.listacompras.action.SELECT_BACKUP_FOLDER";
    public static final String ACTION_SELECT_RESTORE_FILE =
            "br.com.dragonboard.listacompras.action.SELECT_RESTORE_FILE";
    private static final long SCAN_TIMEOUT_MS = 1500L;
    private static final int REQUEST_BACKUP_FOLDER = 2101;
    private static final int REQUEST_RESTORE_FILE = 2102;
    private final StringBuilder scanBuffer = new StringBuilder();
    private long lastCharacterAt;
    private final Handler handler = new Handler();
    private ShoppingListService shoppingList;
    private DatabaseBackupManager backupManager;
    private BackupPreferences backupPreferences;
    private ServerStatus serverStatus;
    private HttpsSettings httpsSettings;
    private CartAdapter adapter;
    private TextView status;
    private TextView total;
    private TextView serverAddress;
    private TextView backupStatus;
    private View backupButton;
    private View restoreButton;
    private ListView cartList;
    private final Runnable addressUpdater = new Runnable() {
        @Override public void run() {
            refreshServerAddress();
            handler.postDelayed(this, 3000L);
        }
    };

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        setContentView(R.layout.activity_main);
        AppContainer container = ShoppingApplication.container(this);
        shoppingList = container.shoppingListService;
        backupManager = container.databaseBackupManager;
        backupPreferences = container.backupPreferences;
        serverStatus = container.serverStatus;
        httpsSettings = container.httpsSettings;
        startService(new Intent(this, LocalHttpServerService.class));
        adapter = new CartAdapter(this);
        status = (TextView) findViewById(R.id.scanStatus);
        total = (TextView) findViewById(R.id.totalView);
        serverAddress = (TextView) findViewById(R.id.serverAddress);
        backupStatus = (TextView) findViewById(R.id.backupStatus);
        backupButton = findViewById(R.id.backupButton);
        restoreButton = findViewById(R.id.restoreButton);
        cartList = (ListView) findViewById(R.id.cartList);
        cartList.setAdapter(adapter);
        cartList.setEmptyView(findViewById(R.id.emptyView));
        findViewById(R.id.clearButton).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { shoppingList.clear(); refresh("Carrinho limpo"); }
        });
        backupButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) {
                if (backupManager.isConfigured()) runBackupNow();
                else selectBackupFolder();
            }
        });
        backupButton.setOnLongClickListener(new View.OnLongClickListener() {
            @Override public boolean onLongClick(View view) {
                selectBackupFolder();
                return true;
            }
        });
        restoreButton.setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { selectRestoreFile(); }
        });
        refresh(getString(R.string.scan_hint));
        refreshBackupStatus();
        handleAction(getIntent());
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleAction(intent);
    }

    @Override protected void onResume() {
        super.onResume();
        handler.removeCallbacks(addressUpdater);
        handler.post(addressUpdater);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(addressUpdater);
        super.onPause();
    }

    @SuppressLint("WrongConstant")
    @Override protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        if (requestCode == REQUEST_BACKUP_FOLDER) {
            Uri folderUri = data.getData();
            int flags = data.getFlags() &
                    (Intent.FLAG_GRANT_READ_URI_PERMISSION |
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
            try {
                getContentResolver().takePersistableUriPermission(folderUri, flags);
                Uri previous = backupPreferences.getFolderUri();
                if (previous != null && !previous.equals(folderUri)) {
                    try {
                        getContentResolver().releasePersistableUriPermission(previous,
                                Intent.FLAG_GRANT_READ_URI_PERMISSION |
                                        Intent.FLAG_GRANT_WRITE_URI_PERMISSION);
                    } catch (SecurityException ignored) {
                    }
                }
                backupPreferences.setFolderUri(folderUri);
                BackupScheduler.scheduleIfConfigured(this);
                refreshBackupStatus();
                runBackupNow();
            } catch (SecurityException error) {
                Toast.makeText(this, "A pasta não concedeu acesso permanente",
                        Toast.LENGTH_LONG).show();
            }
        } else if (requestCode == REQUEST_RESTORE_FILE) {
            confirmRestore(data.getData());
        }
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        if (event.getAction() != KeyEvent.ACTION_DOWN) return super.dispatchKeyEvent(event);
        int code = event.getKeyCode();
        if (code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER) {
            if (scanBuffer.length() > 0) {
                processScan(scanBuffer.toString().trim());
                scanBuffer.setLength(0);
                return true;
            }
            return super.dispatchKeyEvent(event);
        }
        int unicode = event.getUnicodeChar(event.getMetaState());
        if (unicode > 0 && !Character.isISOControl((char) unicode)) {
            long now = SystemClock.elapsedRealtime();
            if (now - lastCharacterAt > SCAN_TIMEOUT_MS) scanBuffer.setLength(0);
            scanBuffer.append((char) unicode);
            lastCharacterAt = now;
            status.setText("Lendo: " + scanBuffer.toString());
            return true;
        }
        return super.dispatchKeyEvent(event);
    }

    private void processScan(String barcode) {
        if ("CMD:CLEAR".equalsIgnoreCase(barcode) || "900000000001".equals(barcode)) {
            shoppingList.clear(); refresh("Comando: carrinho limpo"); return;
        }
        if ("CMD:UNDO".equalsIgnoreCase(barcode) || "900000000002".equals(barcode)) {
            shoppingList.undoLastUnit(); refresh("Comando: último item desfeito"); return;
        }
        if ("CMD:FINISH".equalsIgnoreCase(barcode) || "900000000003".equals(barcode)) {
            shoppingList.finish(); refresh("Lista planejada finalizada e salva"); return;
        }
        if ("CMD:BACKUP".equalsIgnoreCase(barcode) || "900000000006".equals(barcode)) {
            if (!backupButton.isEnabled()) {
                status.setText("Backup já está em andamento");
            } else if (backupManager.isConfigured()) {
                status.setText("Comando: iniciando backup em nuvem");
                runBackupNow();
            } else {
                status.setText("Backup em nuvem ainda não configurado");
                Toast.makeText(this, "Destino de backup não configurado",
                        Toast.LENGTH_LONG).show();
            }
            return;
        }
        if ("CMD:UP".equalsIgnoreCase(barcode) || "900000000004".equals(barcode)) {
            scrollCart(-1); return;
        }
        if ("CMD:DOWN".equalsIgnoreCase(barcode) || "900000000005".equals(barcode)) {
            scrollCart(1); return;
        }
        if (shoppingList.addBarcode(barcode)) refresh("Adicionado: " + barcode);
        else {
            refresh("Código não cadastrado: " + barcode);
            Toast.makeText(this, "Produto não encontrado", Toast.LENGTH_SHORT).show();
        }
    }

    private void scrollCart(int direction) {
        int distance = Math.max(1, cartList.getHeight() * 3 / 4);
        cartList.smoothScrollBy(direction * distance, 250);
        status.setText(direction < 0 ? "Lista: página acima" : "Lista: página abaixo");
    }

    private void refresh(String message) {
        List<CartItem> items = shoppingList.getCurrentItems();
        adapter.replace(items);
        int count = 0;
        long cents = 0;
        for (CartItem item : items) { count += item.quantity; cents += item.priceCents * item.quantity; }
        total.setText(String.format(Locale.getDefault(), getString(R.string.total_format), count, cents / 100.0));
        status.setText(message);
    }

    private void handleAction(Intent intent) {
        if (intent == null) return;
        String action = intent.getAction();
        if (ACTION_SELECT_BACKUP_FOLDER.equals(action)) {
            intent.setAction(null);
            selectBackupFolder();
        } else if (ACTION_SELECT_RESTORE_FILE.equals(action)) {
            intent.setAction(null);
            selectRestoreFile();
        }
    }

    private void selectBackupFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION |
                Intent.FLAG_GRANT_WRITE_URI_PERMISSION |
                Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION |
                Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_BACKUP_FOLDER);
        } catch (RuntimeException error) {
            Toast.makeText(this,
                    "Nenhum seletor de pastas está disponível neste Android",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void selectRestoreFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.setType("*/*");
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivityForResult(intent, REQUEST_RESTORE_FILE);
        } catch (RuntimeException error) {
            Toast.makeText(this,
                    "Nenhum seletor de arquivos está disponível neste Android",
                    Toast.LENGTH_LONG).show();
        }
    }

    private void runBackupNow() {
        setBackupControlsEnabled(false);
        backupStatus.setText(R.string.backup_running);
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    final BackupResult result =
                            backupManager.backupToConfiguredDestinations();
                    handler.post(new Runnable() {
                        @Override public void run() {
                            setBackupControlsEnabled(true);
                            refreshBackupStatus();
                            Toast.makeText(MainActivity.this,
                                    "Backup criado: " + result.fileName,
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (final Exception error) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            setBackupControlsEnabled(true);
                            refreshBackupStatus();
                            Toast.makeText(MainActivity.this,
                                    "Falha no backup: " + safeMessage(error),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }, "shopping-backup-manual").start();
    }

    private void confirmRestore(final Uri sourceUri) {
        new AlertDialog.Builder(this)
                .setTitle(R.string.restore_confirm_title)
                .setMessage(R.string.restore_confirm_message)
                .setNegativeButton(android.R.string.cancel, null)
                .setPositiveButton(R.string.restore, new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        runRestore(sourceUri);
                    }
                })
                .show();
    }

    private void runRestore(final Uri sourceUri) {
        setBackupControlsEnabled(false);
        backupStatus.setText(R.string.restore_running);
        stopService(new Intent(this, LocalHttpServerService.class));
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    backupManager.restoreFromUri(sourceUri);
                    handler.post(new Runnable() {
                        @Override public void run() {
                            startService(new Intent(MainActivity.this,
                                    LocalHttpServerService.class));
                            setBackupControlsEnabled(true);
                            refresh(getString(R.string.restore_success));
                            refreshBackupStatus();
                            Toast.makeText(MainActivity.this,
                                    R.string.restore_success, Toast.LENGTH_LONG).show();
                        }
                    });
                } catch (final Exception error) {
                    handler.post(new Runnable() {
                        @Override public void run() {
                            startService(new Intent(MainActivity.this,
                                    LocalHttpServerService.class));
                            setBackupControlsEnabled(true);
                            refreshBackupStatus();
                            Toast.makeText(MainActivity.this,
                                    "Restauração cancelada: " + safeMessage(error),
                                    Toast.LENGTH_LONG).show();
                        }
                    });
                }
            }
        }, "shopping-restore").start();
    }

    private void refreshBackupStatus() {
        if (!backupManager.isConfigured()) {
            backupStatus.setText(R.string.backup_not_configured);
            return;
        }
        long lastSuccess = backupPreferences.getLastSuccessAt();
        String error = backupPreferences.getLastError();
        if (error != null) {
            backupStatus.setText(getString(R.string.backup_last_error, error));
        } else if (lastSuccess == 0L) {
            backupStatus.setText(backupManager.isCloudConfigured() ?
                    R.string.backup_cloud_configured_waiting :
                    R.string.backup_configured_waiting);
        } else {
            SimpleDateFormat format =
                    new SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault());
            backupStatus.setText(getString(backupManager.isCloudConfigured() ?
                            R.string.backup_cloud_last_success :
                            R.string.backup_last_success,
                    format.format(new Date(lastSuccess))));
        }
    }

    private void setBackupControlsEnabled(boolean enabled) {
        backupButton.setEnabled(enabled);
        restoreButton.setEnabled(enabled);
    }

    private String safeMessage(Exception error) {
        return error.getMessage() == null ? "erro desconhecido" : error.getMessage();
    }

    private void refreshServerAddress() {
        String address = NetworkAddressResolver.findLocalIpv4Address();
        if (address == null) {
            serverAddress.setText(R.string.panel_waiting_network);
        } else if (!httpsSettings.isConfigured()) {
            serverAddress.setText(R.string.panel_https_configure);
        } else if (serverStatus.isRunning()) {
            serverAddress.setText(getString(R.string.panel_address_format,
                    HttpsConfiguration.publicBaseUrl(httpsSettings.hostname())));
        } else if (serverStatus.isProvisioning()) {
            serverAddress.setText(R.string.panel_https_provisioning);
        } else if (serverStatus.getError() != null) {
            serverAddress.setText(R.string.panel_unavailable);
        } else {
            serverAddress.setText(R.string.panel_starting);
        }
    }
}
