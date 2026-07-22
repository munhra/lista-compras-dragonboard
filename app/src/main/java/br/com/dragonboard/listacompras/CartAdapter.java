package br.com.dragonboard.listacompras;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.BaseAdapter;
import android.widget.ImageView;
import android.widget.TextView;

import android.util.LruCache;

import java.io.File;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

final class CartAdapter extends BaseAdapter {
    private final LayoutInflater inflater;
    private final File filesDirectory;
    private final LruCache<String, Bitmap> imageCache;
    private List<CartItem> items = new ArrayList<CartItem>();

    CartAdapter(Context context) {
        inflater = LayoutInflater.from(context);
        filesDirectory = context.getFilesDir();
        int cacheSizeKb = (int) Math.min(4096, Math.max(1024, Runtime.getRuntime().maxMemory() / 1024 / 16));
        imageCache = new LruCache<String, Bitmap>(cacheSizeKb) {
            @Override protected int sizeOf(String key, Bitmap bitmap) {
                return bitmap.getByteCount() / 1024;
            }
        };
    }
    void replace(List<CartItem> newItems) { items = newItems; notifyDataSetChanged(); }
    @Override public int getCount() { return items.size(); }
    @Override public CartItem getItem(int position) { return items.get(position); }
    @Override public long getItemId(int position) { return position; }

    @Override public View getView(int position, View view, ViewGroup parent) {
        Holder holder;
        if (view == null) {
            view = inflater.inflate(R.layout.cart_row, parent, false);
            holder = new Holder();
            holder.image = (ImageView) view.findViewById(R.id.productImage);
            holder.name = (TextView) view.findViewById(R.id.productName);
            holder.barcode = (TextView) view.findViewById(R.id.productBarcode);
            holder.quantity = (TextView) view.findViewById(R.id.productQuantity);
            holder.subtotal = (TextView) view.findViewById(R.id.productSubtotal);
            view.setTag(holder);
        } else holder = (Holder) view.getTag();
        CartItem item = getItem(position);
        holder.image.setImageBitmap(loadImage(item.imagePath));
        holder.name.setText(item.name);
        holder.barcode.setText(item.barcode);
        holder.quantity.setText("x " + item.quantity);
        holder.subtotal.setText(String.format(Locale.getDefault(), "R$ %.2f", item.priceCents * item.quantity / 100.0));
        return view;
    }

    private Bitmap loadImage(String imagePath) {
        if (imagePath == null || imagePath.length() == 0 || imagePath.contains("..")) return null;
        Bitmap cached = imageCache.get(imagePath);
        if (cached != null) return cached;
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = 4;
        Bitmap bitmap = BitmapFactory.decodeFile(new File(filesDirectory, imagePath).getAbsolutePath(), options);
        if (bitmap != null) imageCache.put(imagePath, bitmap);
        return bitmap;
    }

    private static final class Holder {
        ImageView image;
        TextView name;
        TextView barcode;
        TextView quantity;
        TextView subtotal;
    }
}
