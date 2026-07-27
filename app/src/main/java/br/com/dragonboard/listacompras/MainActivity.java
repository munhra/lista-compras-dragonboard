package br.com.dragonboard.listacompras;

import android.app.Activity;
import android.content.Intent;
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

import br.com.dragonboard.listacompras.network.NetworkAddressResolver;
import br.com.dragonboard.listacompras.server.LocalHttpServer;
import br.com.dragonboard.listacompras.server.LocalHttpServerService;
import br.com.dragonboard.listacompras.service.ShoppingListService;

public final class MainActivity extends Activity {
    private static final long SCAN_TIMEOUT_MS = 1500L;
    private final StringBuilder scanBuffer = new StringBuilder();
    private long lastCharacterAt;
    private final Handler handler = new Handler();
    private ShoppingListService shoppingList;
    private ServerStatus serverStatus;
    private CartAdapter adapter;
    private TextView status;
    private TextView total;
    private TextView serverAddress;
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
        serverStatus = container.serverStatus;
        startService(new Intent(this, LocalHttpServerService.class));
        adapter = new CartAdapter(this);
        status = (TextView) findViewById(R.id.scanStatus);
        total = (TextView) findViewById(R.id.totalView);
        serverAddress = (TextView) findViewById(R.id.serverAddress);
        cartList = (ListView) findViewById(R.id.cartList);
        cartList.setAdapter(adapter);
        cartList.setEmptyView(findViewById(R.id.emptyView));
        findViewById(R.id.clearButton).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { shoppingList.clear(); refresh("Carrinho limpo"); }
        });
        refresh(getString(R.string.scan_hint));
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

    private void refreshServerAddress() {
        String address = NetworkAddressResolver.findLocalIpv4Address();
        if (address == null) {
            serverAddress.setText(R.string.panel_waiting_network);
        } else if (serverStatus.isRunning()) {
            serverAddress.setText(getString(R.string.panel_address_format, address,
                    LocalHttpServer.PORT));
        } else if (serverStatus.getError() != null) {
            serverAddress.setText(R.string.panel_unavailable);
        } else {
            serverAddress.setText(R.string.panel_starting);
        }
    }
}
