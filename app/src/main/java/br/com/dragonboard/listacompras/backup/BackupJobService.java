package br.com.dragonboard.listacompras.backup;

import android.app.job.JobParameters;
import android.app.job.JobService;
import android.util.Log;

import br.com.dragonboard.listacompras.AppContainer;
import br.com.dragonboard.listacompras.ShoppingApplication;

public final class BackupJobService extends JobService {
    private static final String TAG = "BackupJob";
    private volatile boolean stopped;

    @Override public boolean onStartJob(final JobParameters parameters) {
        stopped = false;
        final AppContainer container = ShoppingApplication.container(this);
        new Thread(new Runnable() {
            @Override public void run() {
                boolean retry = false;
                try {
                    if (!stopped) {
                        BackupResult result =
                                container.databaseBackupManager
                                        .backupToConfiguredDestinations();
                        Log.i(TAG, "Backup automático criado: " + result.fileName);
                    }
                } catch (Exception error) {
                    retry = true;
                    Log.e(TAG, "Falha no backup automático", error);
                } finally {
                    if (!stopped) jobFinished(parameters, retry);
                }
            }
        }, "shopping-backup-job").start();
        return true;
    }

    @Override public boolean onStopJob(JobParameters parameters) {
        stopped = true;
        return true;
    }
}
