package br.com.dragonboard.listacompras.backup;

import android.content.ContentResolver;
import android.content.Context;
import android.database.Cursor;
import android.database.sqlite.SQLiteDatabase;
import android.net.Uri;
import android.provider.DocumentsContract;
import android.util.Log;

import br.com.dragonboard.listacompras.ShoppingDb;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

public final class DatabaseBackupManager {
    private static final String TAG = "DatabaseBackup";
    private static final String MIME_SQLITE = "application/vnd.sqlite3";
    private static final String RESTORE_REPLACEMENT = "shopping.restore-new";
    private static final String RESTORE_ROLLBACK = "shopping.restore-rollback";
    private static final String[] REQUIRED_TABLES = {
            "products", "product_gtins", "shopping_items", "shopping_lists",
            "purchases", "purchase_items"
    };

    private final Context context;
    private final ShoppingDb database;
    private final BackupPreferences preferences;
    private final CloudBackupClient cloudClient;

    public DatabaseBackupManager(Context context, ShoppingDb database,
                                 BackupPreferences preferences,
                                 CloudBackupClient cloudClient) {
        this.context = context.getApplicationContext();
        this.database = database;
        this.preferences = preferences;
        this.cloudClient = cloudClient;
    }

    @Deprecated
    public synchronized BackupResult backupToConfiguredFolder() throws IOException {
        return backupToConfiguredDestinations();
    }

    public boolean isConfigured() {
        return preferences.isConfigured() || cloudClient.isConfigured();
    }

    public boolean isCloudConfigured() {
        return cloudClient.isConfigured();
    }

    public synchronized BackupResult backupToConfiguredDestinations() throws IOException {
        Uri folderUri = preferences.getFolderUri();
        boolean cloudConfigured = cloudClient.isConfigured();
        if (folderUri == null && !cloudConfigured) {
            throw new IllegalStateException("Nenhum destino de backup foi configurado");
        }
        long now = System.currentTimeMillis();
        String fileName = BackupFilePolicy.fileName(now);
        File localCopy = new File(context.getCacheDir(), "backup-upload.sqlite");
        try {
            createConsistentCopy(localCopy);
            boolean localSaved = false;
            boolean cloudSaved = false;
            String sha256 = null;
            IOException failure = null;

            if (cloudConfigured) {
                try {
                    CloudBackupReceipt receipt = cloudClient.upload(localCopy, fileName);
                    cloudSaved = true;
                    sha256 = receipt.sha256;
                } catch (IOException error) {
                    failure = error;
                }
            }
            if (folderUri != null) {
                try {
                    writeToFolder(folderUri, fileName, localCopy);
                    localSaved = true;
                    pruneOldBackups(folderUri);
                } catch (IOException error) {
                    if (failure == null) failure = error;
                    else failure.addSuppressed(error);
                }
            }
            if (failure != null) {
                String completed = cloudSaved ? " (cópia na nuvem concluída)" :
                        localSaved ? " (cópia local concluída)" : "";
                throw new IOException(failure.getMessage() + completed, failure);
            }

            preferences.recordSuccess(now, fileName, cloudSaved);
            return new BackupResult(fileName, now, localCopy.length(),
                    localSaved, cloudSaved, sha256);
        } catch (IOException error) {
            preferences.recordError(error.getMessage());
            throw error;
        } catch (RuntimeException error) {
            preferences.recordError(error.getMessage());
            throw error;
        } finally {
            deleteQuietly(localCopy);
        }
    }

    public synchronized File restoreFromUri(Uri sourceUri) throws IOException {
        File candidate = new File(context.getCacheDir(), "restore-candidate.sqlite");
        File databaseFile = context.getDatabasePath(ShoppingDb.DB_NAME);
        File replacement = new File(databaseFile.getParentFile(), RESTORE_REPLACEMENT);
        File rollback = new File(databaseFile.getParentFile(), RESTORE_ROLLBACK);
        File safetyDirectory = new File(context.getFilesDir(), "restore-safety");
        if (!safetyDirectory.exists() && !safetyDirectory.mkdirs()) {
            throw new IOException("Não foi possível criar a pasta de segurança");
        }
        File safetyCopy = new File(safetyDirectory,
                "antes-restauracao-" + BackupFilePolicy.fileName(
                        System.currentTimeMillis()));

        deleteQuietly(candidate);
        deleteQuietly(replacement);
        deleteQuietly(rollback);
        copyFromUri(sourceUri, candidate);
        validateDatabase(candidate, true);
        createConsistentCopy(safetyCopy);
        copyFile(candidate, replacement);
        validateDatabase(replacement, true);

        database.close();
        deleteDatabaseSidecars(databaseFile);
        boolean movedCurrent = databaseFile.renameTo(rollback);
        if (!movedCurrent) {
            throw new IOException("Não foi possível preparar o banco atual para restauração");
        }
        boolean installed = replacement.renameTo(databaseFile);
        if (!installed) {
            rollback.renameTo(databaseFile);
            throw new IOException("Não foi possível instalar o banco restaurado");
        }

        try {
            validateOpenDatabase(database.getWritableDatabase(), false);
            deleteQuietly(rollback);
            pruneSafetyCopies(safetyDirectory);
            return safetyCopy;
        } catch (RuntimeException error) {
            database.close();
            deleteQuietly(databaseFile);
            if (!rollback.renameTo(databaseFile)) {
                throw new IOException(
                        "A restauração falhou e o banco anterior precisa ser recuperado de " +
                                safetyCopy.getAbsolutePath(), error);
            }
            database.getWritableDatabase();
            throw new IOException("Backup inválido; o banco anterior foi recuperado", error);
        } finally {
            deleteQuietly(candidate);
            deleteQuietly(replacement);
        }
    }

    public static void recoverInterruptedRestore(Context context) {
        Context appContext = context.getApplicationContext();
        File databaseFile = appContext.getDatabasePath(ShoppingDb.DB_NAME);
        File directory = databaseFile.getParentFile();
        File replacement = new File(directory, RESTORE_REPLACEMENT);
        File rollback = new File(directory, RESTORE_ROLLBACK);
        if (!databaseFile.exists() && rollback.exists()) {
            if (rollback.renameTo(databaseFile)) {
                Log.w(TAG, "Banco anterior recuperado após restauração interrompida");
            } else {
                Log.e(TAG, "Não foi possível recuperar a restauração interrompida");
            }
        } else if (databaseFile.exists() && rollback.exists() && !rollback.delete()) {
            Log.w(TAG, "Arquivo de rollback antigo não pôde ser removido");
        }
        if (replacement.exists() && !replacement.delete()) {
            Log.w(TAG, "Arquivo de restauração incompleto não pôde ser removido");
        }
    }

    private void createConsistentCopy(File destination) throws IOException {
        deleteQuietly(destination);
        SQLiteDatabase db = database.getWritableDatabase();
        if (db.isWriteAheadLoggingEnabled()) {
            throw new IllegalStateException(
                    "Backup cancelado: modo WAL não é suportado nesta versão");
        }
        db.beginTransaction();
        try {
            copyFile(context.getDatabasePath(ShoppingDb.DB_NAME), destination);
            db.setTransactionSuccessful();
        } finally {
            db.endTransaction();
        }
        validateDatabase(destination, false);
    }

    private void writeToFolder(Uri treeUri, String fileName, File source)
            throws IOException {
        ContentResolver resolver = context.getContentResolver();
        String rootDocumentId = DocumentsContract.getTreeDocumentId(treeUri);
        Uri rootDocument = DocumentsContract.buildDocumentUriUsingTree(
                treeUri, rootDocumentId);
        Uri target = DocumentsContract.createDocument(
                resolver, rootDocument, MIME_SQLITE, fileName);
        if (target == null) {
            throw new IOException("O provedor não criou o arquivo de backup");
        }
        boolean completed = false;
        try {
            OutputStream output = resolver.openOutputStream(target, "w");
            if (output == null) {
                throw new IOException("A pasta selecionada não aceita gravação");
            }
            try {
                copy(new FileInputStream(source), output);
            } finally {
                output.close();
            }
            completed = true;
        } finally {
            if (!completed) {
                try {
                    DocumentsContract.deleteDocument(resolver, target);
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void copyFromUri(Uri sourceUri, File destination) throws IOException {
        InputStream input = context.getContentResolver().openInputStream(sourceUri);
        if (input == null) throw new IOException("Não foi possível abrir o backup selecionado");
        OutputStream output = new FileOutputStream(destination);
        try {
            copy(input, output);
        } finally {
            try {
                input.close();
            } finally {
                output.close();
            }
        }
    }

    private void validateDatabase(File file, boolean allowPreviousVersion) throws IOException {
        if (!file.isFile() || file.length() < 4096) {
            throw new IOException("O arquivo selecionado não é um backup SQLite válido");
        }
        SQLiteDatabase copy = null;
        try {
            copy = SQLiteDatabase.openDatabase(file.getAbsolutePath(), null,
                    SQLiteDatabase.OPEN_READONLY |
                            SQLiteDatabase.NO_LOCALIZED_COLLATORS);
            validateOpenDatabase(copy, allowPreviousVersion);
        } catch (RuntimeException error) {
            throw new IOException("O arquivo SQLite está inválido ou corrompido", error);
        } finally {
            if (copy != null) copy.close();
        }
    }

    private void validateOpenDatabase(SQLiteDatabase db, boolean allowPreviousVersion) {
        Cursor integrity = db.rawQuery("PRAGMA integrity_check(1)", null);
        try {
            if (!integrity.moveToFirst() ||
                    !"ok".equalsIgnoreCase(integrity.getString(0))) {
                throw new IllegalArgumentException("A verificação de integridade falhou");
            }
        } finally {
            integrity.close();
        }

        int databaseVersion;
        Cursor version = db.rawQuery("PRAGMA user_version", null);
        try {
            if (!version.moveToFirst()) {
                throw new IllegalArgumentException("O backup não informa a versão do banco");
            }
            databaseVersion = version.getInt(0);
            boolean supported = databaseVersion == ShoppingDb.DB_VERSION ||
                    (allowPreviousVersion && databaseVersion >= 10 &&
                            databaseVersion < ShoppingDb.DB_VERSION);
            if (!supported) {
                throw new IllegalArgumentException("O backup deve pertencer a uma versão entre " +
                        "10 e " + ShoppingDb.DB_VERSION);
            }
        } finally {
            version.close();
        }

        for (String table : REQUIRED_TABLES) {
            requireTable(db, table);
        }
        if (databaseVersion >= 12) requireTable(db, "product_images");
    }

    private void requireTable(SQLiteDatabase db, String table) {
        Cursor cursor = db.rawQuery(
                "SELECT 1 FROM sqlite_master WHERE type = 'table' AND name = ?",
                new String[]{table});
        try {
            if (!cursor.moveToFirst()) {
                throw new IllegalArgumentException(
                        "O backup não contém a tabela " + table);
            }
        } finally {
            cursor.close();
        }
    }

    private void pruneOldBackups(Uri treeUri) {
        ContentResolver resolver = context.getContentResolver();
        Cursor cursor = null;
        try {
            String rootId = DocumentsContract.getTreeDocumentId(treeUri);
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(
                    treeUri, rootId);
            cursor = resolver.query(children, new String[]{
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED
            }, null, null, null);
            if (cursor == null) return;
            List<RemoteBackup> backups = new ArrayList<RemoteBackup>();
            while (cursor.moveToNext()) {
                String name = cursor.getString(1);
                if (BackupFilePolicy.isManagedBackup(name)) {
                    backups.add(new RemoteBackup(cursor.getString(0), name,
                            cursor.isNull(2) ? 0L : cursor.getLong(2)));
                }
            }
            Collections.sort(backups, new Comparator<RemoteBackup>() {
                @Override public int compare(RemoteBackup left, RemoteBackup right) {
                    int time = Long.compare(right.modifiedAt, left.modifiedAt);
                    return time != 0 ? time : right.name.compareTo(left.name);
                }
            });
            for (int index = BackupFilePolicy.MAX_REMOTE_BACKUPS;
                 index < backups.size(); index++) {
                Uri document = DocumentsContract.buildDocumentUriUsingTree(
                        treeUri, backups.get(index).documentId);
                DocumentsContract.deleteDocument(resolver, document);
            }
        } catch (Exception error) {
            Log.w(TAG, "Backup criado, mas a retenção não pôde ser aplicada", error);
        } finally {
            if (cursor != null) cursor.close();
        }
    }

    private void pruneSafetyCopies(File directory) {
        File[] files = directory.listFiles();
        if (files == null || files.length <= 3) return;
        List<File> copies = new ArrayList<File>();
        Collections.addAll(copies, files);
        Collections.sort(copies, new Comparator<File>() {
            @Override public int compare(File left, File right) {
                return Long.compare(right.lastModified(), left.lastModified());
            }
        });
        for (int index = 3; index < copies.size(); index++) {
            deleteQuietly(copies.get(index));
        }
    }

    private void deleteDatabaseSidecars(File databaseFile) {
        deleteQuietly(new File(databaseFile.getPath() + "-journal"));
        deleteQuietly(new File(databaseFile.getPath() + "-wal"));
        deleteQuietly(new File(databaseFile.getPath() + "-shm"));
    }

    private void copyFile(File source, File destination) throws IOException {
        File parent = destination.getParentFile();
        if (parent != null && !parent.exists() && !parent.mkdirs()) {
            throw new IOException("Não foi possível criar a pasta do backup");
        }
        InputStream input = new FileInputStream(source);
        OutputStream output = new FileOutputStream(destination);
        try {
            copy(input, output);
        } finally {
            try {
                input.close();
            } finally {
                output.close();
            }
        }
    }

    private void copy(InputStream input, OutputStream output) throws IOException {
        byte[] buffer = new byte[64 * 1024];
        int read;
        while ((read = input.read(buffer)) != -1) {
            output.write(buffer, 0, read);
        }
        output.flush();
    }

    private void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            Log.w(TAG, "Não foi possível remover " + file.getAbsolutePath());
        }
    }

    private static final class RemoteBackup {
        final String documentId;
        final String name;
        final long modifiedAt;

        RemoteBackup(String documentId, String name, long modifiedAt) {
            this.documentId = documentId;
            this.name = name;
            this.modifiedAt = modifiedAt;
        }
    }
}
