package br.com.dragonboard.listacompras;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.net.wifi.WifiManager;
import android.os.SystemClock;
import android.util.Log;

import br.com.dragonboard.listacompras.server.LocalHttpServerService;

public final class WifiBootReceiver extends BroadcastReceiver {
    private static final String TAG = "WifiBootReceiver";
    private static final String ACTION_ENABLE_WIFI =
            "br.com.dragonboard.listacompras.action.ENABLE_WIFI_AFTER_BOOT";
    private static final long STARTUP_DELAY_MS = 20_000L;

    @Override
    public void onReceive(Context context, Intent intent) {
        if (intent == null) {
            return;
        }

        if (Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())) {
            scheduleWifiEnable(context);
        } else if (ACTION_ENABLE_WIFI.equals(intent.getAction())) {
            enableWifi(context);
            context.startService(new Intent(context, LocalHttpServerService.class));
            launchMainActivity(context);
        }
    }

    private void scheduleWifiEnable(Context context) {
        AlarmManager alarmManager =
                (AlarmManager) context.getSystemService(Context.ALARM_SERVICE);
        if (alarmManager == null) {
            Log.w(TAG, "AlarmManager indisponivel; tentando ativar o Wi-Fi imediatamente");
            enableWifi(context);
            return;
        }

        Intent retryIntent = new Intent(context, WifiBootReceiver.class);
        retryIntent.setAction(ACTION_ENABLE_WIFI);
        PendingIntent pendingIntent = PendingIntent.getBroadcast(
                context,
                0,
                retryIntent,
                PendingIntent.FLAG_UPDATE_CURRENT);

        alarmManager.set(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                SystemClock.elapsedRealtime() + STARTUP_DELAY_MS,
                pendingIntent);
        Log.i(TAG, "Ativacao do Wi-Fi agendada para 20 segundos apos o boot");
    }

    private void enableWifi(Context context) {
        WifiManager wifiManager =
                (WifiManager) context.getApplicationContext()
                        .getSystemService(Context.WIFI_SERVICE);

        if (wifiManager == null) {
            Log.w(TAG, "WifiManager indisponivel");
            return;
        }

        if (wifiManager.isWifiEnabled()) {
            Log.i(TAG, "Wi-Fi ja estava ativado");
            return;
        }

        boolean requested = wifiManager.setWifiEnabled(true);
        if (requested) {
            Log.i(TAG, "Solicitacao atrasada para ativar o Wi-Fi enviada");
        } else {
            Log.w(TAG, "Android recusou a solicitacao para ativar o Wi-Fi no boot");
        }
    }

    private void launchMainActivity(Context context) {
        Intent activityIntent = new Intent(context, MainActivity.class);
        activityIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP);
        context.startActivity(activityIntent);
        Log.i(TAG, "Aplicativo iniciado automaticamente em portrait");
    }
}
