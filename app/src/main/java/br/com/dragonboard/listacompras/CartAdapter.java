package br.com.dragonboard.listacompras;

import android.content.Context;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.TextView;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class CartAdapter extends BaseAdapter {
    private final LayoutInflater inflater;
    private List<CartItem> items = new ArrayList<CartItem>();

    CartAdapter(Context context) { inflater = LayoutInflater.from(context); }
    void replace(List<CartItem> newItems) { items = newItems; notifyDataSetChanged(); }
    @Override public int getCount() { return items.size(); }
    @Override public CartItem getItem(int position) { return items.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override public View getView(int position, View view, ViewGroup parent) {
        Holder holder;
        if (view == null) {
            view = inflater.inflate(R.layout.cart_row, parent, false);
            holder = new Holder();
            holder.name = (TextView) view.findViewById(R.id.productName);
            holder.quantity = (TextView) view.findViewById(R.id.productQuantity);
            holder.subtotal = (TextView) view.findViewById(R.id.productSubtotal);
            view.setTag(holder);
        } else holder = (Holder) view.getTag();
        CartItem item = getItem(position);
        holder.name.setText(item.name + "\n" + item.barcode);
        holder.quantity.setText("x " + item.quantity);
        holder.subtotal.setText(String.format(Locale.getDefault(), "R$ %.2f", item.priceCents * item.quantity / 100.0));
        return view;
    }

    private static final class Holder { TextView name; TextView quantity; TextView subtotal; }
}
