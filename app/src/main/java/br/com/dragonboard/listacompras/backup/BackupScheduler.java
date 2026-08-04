package br.com.dragonboard.listacompras.backup;

import android.app.job.JobInfo;
import android.app.job.JobScheduler;
import android.content.ComponentName;
import android.content.Context;
import android.util.Log;

import br.com.dragonboard.listacompras.server.HttpsSettings;

public final class BackupScheduler {
    private static final String TAG = "BackupScheduler";
    private static final int JOB_ID = 41022;
    private static final long INTERVAL_MS = 24L * 60L * 60L * 1000L;

    private BackupScheduler() {
    }

    public static void scheduleIfConfigured(Context context) {
        Context appContext = context.getApplicationContext();
        boolean localConfigured = new BackupPreferences(appContext).isConfigured();
        boolean cloudConfigured = new HttpsSettings(appContext).isBackupConfigured();
        if (!localConfigured && !cloudConfigured) {
            cancel(appContext);
            return;
        }
        JobScheduler scheduler =
                (JobScheduler) appContext.getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler == null) {
            Log.w(TAG, "JobScheduler indisponível");
            return;
        }
        JobInfo job = new JobInfo.Builder(JOB_ID,
                new ComponentName(appContext, BackupJobService.class))
                .setRequiredNetworkType(JobInfo.NETWORK_TYPE_UNMETERED)
                .setPersisted(true)
                .setPeriodic(INTERVAL_MS)
                .build();
        int result = scheduler.schedule(job);
        if (result == JobScheduler.RESULT_SUCCESS) {
            Log.i(TAG, "Backup automático diário agendado");
        } else {
            Log.w(TAG, "Android recusou o agendamento do backup");
        }
    }

    public static void cancel(Context context) {
        JobScheduler scheduler = (JobScheduler) context.getApplicationContext()
                .getSystemService(Context.JOB_SCHEDULER_SERVICE);
        if (scheduler != null) scheduler.cancel(JOB_ID);
    }
}
