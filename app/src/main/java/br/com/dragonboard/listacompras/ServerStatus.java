package br.com.dragonboard.listacompras;

public final class ServerStatus {
    private volatile boolean running;
    private volatile String error;

    public boolean isRunning() {
        return running;
    }

    public String getError() {
        return error;
    }

    public void markRunning() {
        running = true;
        error = null;
    }

    public void markStopped() {
        running = false;
    }

    public void markError(String message) {
        running = false;
        error = message;
    }
}
