package br.com.dragonboard.listacompras;

import android.app.Activity;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.View;
import android.view.WindowManager;
import android.widget.ListView;
import android.widget.TextView;
import android.widget.Toast;

import java.util.List;
import java.util.Locale;

public final class MainActivity extends Activity {
    private static final long SCAN_TIMEOUT_MS = 1500L;
    private final StringBuilder scanBuffer = new StringBuilder();
    private long lastCharacterAt;
    private ShoppingDb db;
    private CartAdapter adapter;
    private TextView status;
    private TextView total;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        getWindow().setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN);
        setContentView(R.layout.activity_main);
        enterImmersiveMode();
        db = new ShoppingDb(this);
        adapter = new CartAdapter(this);
        status = (TextView) findViewById(R.id.scanStatus);
        total = (TextView) findViewById(R.id.totalView);
        ListView cartList = (ListView) findViewById(R.id.cartList);
        cartList.setAdapter(adapter);
        cartList.setEmptyView(findViewById(R.id.emptyView));
        findViewById(R.id.clearButton).setOnClickListener(new View.OnClickListener() {
            @Override public void onClick(View view) { db.clearCart(); refresh("Carrinho limpo"); }
        });
        refresh(getString(R.string.scan_hint));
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
            db.clearCart(); refresh("Comando: carrinho limpo"); return;
        }
        if ("CMD:UNDO".equalsIgnoreCase(barcode) || "900000000002".equals(barcode)) {
            db.removeLastUnit(); refresh("Comando: último item desfeito"); return;
        }
        if ("CMD:FINISH".equalsIgnoreCase(barcode) || "900000000003".equals(barcode)) {
            refresh("Compra finalizada (dados mantidos localmente)"); return;
        }
        if (db.addOrIncrement(barcode)) refresh("Adicionado: " + barcode);
        else {
            refresh("Código não cadastrado: " + barcode);
            Toast.makeText(this, "Produto não encontrado", Toast.LENGTH_SHORT).show();
        }
    }

    private void refresh(String message) {
        List<CartItem> items = db.getCart();
        adapter.replace(items);
        int count = 0;
        long cents = 0;
        for (CartItem item : items) { count += item.quantity; cents += item.priceCents * item.quantity; }
        total.setText(String.format(Locale.getDefault(), getString(R.string.total_format), count, cents / 100.0));
        status.setText(message);
    }

    private void enterImmersiveMode() {
        getWindow().getDecorView().setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_FULLSCREEN | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION |
                        View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN |
                        View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_LAYOUT_STABLE);
    }

    @Override public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) enterImmersiveMode();
    }

    @Override protected void onDestroy() {
        if (db != null) db.close();
        super.onDestroy();
    }
}
