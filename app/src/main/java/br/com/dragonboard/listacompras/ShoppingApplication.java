package br.com.dragonboard.listacompras;

import android.app.Application;
import android.content.Context;

import br.com.dragonboard.listacompras.backup.BackupScheduler;
import br.com.dragonboard.listacompras.backup.DatabaseBackupManager;

public final class ShoppingApplication extends Application {
    private AppContainer container;

    @Override public void onCreate() {
        super.onCreate();
        DatabaseBackupManager.recoverInterruptedRestore(this);
        container = new AppContainer(this);
        BackupScheduler.scheduleIfConfigured(this);
    }

    public AppContainer getContainer() {
        return container;
    }

    public static AppContainer container(Context context) {
        return ((ShoppingApplication) context.getApplicationContext()).getContainer();
    }
}
