package br.com.dragonboard.listacompras;

public final class ServerStatus {
    private volatile boolean running;
    private volatile boolean provisioning;
    private volatile String error;

    public boolean isRunning() {
        return running;
    }

    public String getError() {
        return error;
    }

    public boolean isProvisioning() {
        return provisioning;
    }

    public void markRunning() {
        running = true;
        provisioning = false;
        error = null;
    }

    public void markProvisioning(String message) {
        running = false;
        provisioning = true;
        error = message;
    }

    public void markStopped() {
        running = false;
        provisioning = false;
    }

    public void markError(String message) {
        running = false;
        provisioning = false;
        error = message;
    }
}
