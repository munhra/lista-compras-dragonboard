package br.com.dragonboard.listacompras;

import android.app.Application;
import android.content.Context;

public final class ShoppingApplication extends Application {
    private AppContainer container;

    @Override public void onCreate() {
        super.onCreate();
        container = new AppContainer(this);
    }

    public AppContainer getContainer() {
        return container;
    }

    public static AppContainer container(Context context) {
        return ((ShoppingApplication) context.getApplicationContext()).getContainer();
    }
}
