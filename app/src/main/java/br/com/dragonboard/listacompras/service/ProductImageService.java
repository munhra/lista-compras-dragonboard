package br.com.dragonboard.listacompras.service;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Matrix;
import android.graphics.Paint;
import android.media.ExifInterface;
import android.util.Log;

import br.com.dragonboard.listacompras.ProductDetails;
import br.com.dragonboard.listacompras.ProductImageData;
import br.com.dragonboard.listacompras.repository.ProductRepository;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.List;
import java.util.Locale;

public final class ProductImageService {
    public static final long MAX_UPLOAD_BYTES = 12L * 1024L * 1024L;
    private static final String TAG = "ProductImage";
    private static final String MIME_JPEG = "image/jpeg";
    private static final int TARGET_SIZE = 800;
    private static final int MAX_DECODE_SIZE = 1600;
    private static final long MAX_SOURCE_PIXELS = 48L * 1024L * 1024L;

    private final Context context;
    private final ProductRepository repository;

    public ProductImageService(Context context, ProductRepository repository) {
        this.context = context.getApplicationContext();
        this.repository = repository;
        restoreManagedFiles();
    }

    public ProductDetails save(long productId, File uploadedFile) throws IOException {
        requireProduct(productId);
        if (uploadedFile == null || !uploadedFile.isFile() || uploadedFile.length() == 0L) {
            throw new IllegalArgumentException("Selecione uma imagem");
        }
        if (uploadedFile.length() > MAX_UPLOAD_BYTES) {
            throw new IllegalArgumentException("A imagem deve ter no máximo 12 MB");
        }

        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(uploadedFile.getAbsolutePath(), bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalArgumentException(
                    "Formato não reconhecido; envie uma imagem JPG, PNG ou WebP");
        }
        if ((long) bounds.outWidth * (long) bounds.outHeight > MAX_SOURCE_PIXELS) {
            throw new IllegalArgumentException("A imagem possui resolução muito alta");
        }

        BitmapFactory.Options decode = new BitmapFactory.Options();
        decode.inSampleSize = calculateInSampleSize(
                bounds.outWidth, bounds.outHeight, MAX_DECODE_SIZE);
        decode.inPreferredConfig = Bitmap.Config.RGB_565;
        Bitmap source = BitmapFactory.decodeFile(uploadedFile.getAbsolutePath(), decode);
        if (source == null) {
            throw new IllegalArgumentException("Não foi possível abrir a imagem");
        }

        Bitmap oriented = source;
        Bitmap normalized = null;
        try {
            int rotation = readRotation(uploadedFile);
            if (rotation != 0) {
                Matrix matrix = new Matrix();
                matrix.postRotate(rotation);
                oriented = Bitmap.createBitmap(source, 0, 0, source.getWidth(),
                        source.getHeight(), matrix, true);
            }
            normalized = normalize(oriented);
            ByteArrayOutputStream output = new ByteArrayOutputStream(256 * 1024);
            if (!normalized.compress(Bitmap.CompressFormat.JPEG, 88, output)) {
                throw new IOException("Não foi possível preparar a imagem");
            }
            byte[] bytes = output.toByteArray();
            long now = System.currentTimeMillis();
            String relativePath = managedPath(productId);
            String updatedAt = new SimpleDateFormat(
                    "yyyy-MM-dd", Locale.US).format(new Date(now));

            repository.saveUploadedImage(productId, relativePath, MIME_JPEG, bytes,
                    TARGET_SIZE, TARGET_SIZE, now, updatedAt);
            try {
                writeManagedFile(relativePath, bytes);
            } catch (IOException error) {
                Log.w(TAG, "Imagem salva no SQLite; arquivo será refeito na inicialização",
                        error);
            }
            return repository.findDetails(productId);
        } finally {
            if (normalized != null && normalized != oriented && !normalized.isRecycled()) {
                normalized.recycle();
            }
            if (oriented != source && !oriented.isRecycled()) oriented.recycle();
            if (!source.isRecycled()) source.recycle();
        }
    }

    public ProductDetails remove(long productId) {
        requireProduct(productId);
        String oldPath = repository.clearImage(productId);
        if (isManagedImagePath(oldPath)) deleteQuietly(resolve(oldPath));
        return repository.findDetails(productId);
    }

    public ProductImageData getStoredImage(long productId) {
        requireProduct(productId);
        return repository.findStoredImage(productId);
    }

    public void removeDeletedProductFile(String relativePath) {
        if (isManagedImagePath(relativePath)) deleteQuietly(resolve(relativePath));
    }

    public void restoreManagedFiles() {
        try {
            List<ProductImageData> images = repository.listStoredImages();
            for (ProductImageData image : images) {
                if (!isManagedImagePath(image.relativePath)) {
                    Log.w(TAG, "Caminho gerenciado inválido no produto " + image.productId);
                    continue;
                }
                try {
                    writeManagedFile(image.relativePath, image.data);
                } catch (IOException error) {
                    Log.w(TAG, "Não foi possível materializar a imagem do produto " +
                            image.productId, error);
                }
            }
        } catch (RuntimeException error) {
            Log.w(TAG, "Não foi possível restaurar as imagens locais", error);
        }
    }

    public static int calculateInSampleSize(int width, int height, int maxDimension) {
        if (width <= 0 || height <= 0 || maxDimension <= 0) return 1;
        int sample = 1;
        while (width / sample > maxDimension || height / sample > maxDimension) {
            if (sample > Integer.MAX_VALUE / 2) return sample;
            sample *= 2;
        }
        return sample;
    }

    public static boolean isManagedImagePath(String relativePath) {
        return relativePath != null &&
                relativePath.matches("product_images/manual-[1-9][0-9]*\\.jpg");
    }

    private Bitmap normalize(Bitmap source) {
        float scale = Math.min((float) TARGET_SIZE / source.getWidth(),
                (float) TARGET_SIZE / source.getHeight());
        int width = Math.max(1, Math.round(source.getWidth() * scale));
        int height = Math.max(1, Math.round(source.getHeight() * scale));
        Bitmap scaled = Bitmap.createScaledBitmap(source, width, height, true);
        Bitmap canvasBitmap = Bitmap.createBitmap(
                TARGET_SIZE, TARGET_SIZE, Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(canvasBitmap);
        canvas.drawColor(Color.WHITE);
        Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
        canvas.drawBitmap(scaled, (TARGET_SIZE - width) / 2f,
                (TARGET_SIZE - height) / 2f, paint);
        if (scaled != source && !scaled.isRecycled()) scaled.recycle();
        return canvasBitmap;
    }

    private int readRotation(File file) {
        try {
            ExifInterface exif = new ExifInterface(file.getAbsolutePath());
            int orientation = exif.getAttributeInt(ExifInterface.TAG_ORIENTATION,
                    ExifInterface.ORIENTATION_NORMAL);
            if (orientation == ExifInterface.ORIENTATION_ROTATE_90) return 90;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_180) return 180;
            if (orientation == ExifInterface.ORIENTATION_ROTATE_270) return 270;
        } catch (IOException ignored) {
        }
        return 0;
    }

    private String managedPath(long productId) {
        return "product_images/manual-" + productId + ".jpg";
    }

    private void writeManagedFile(String relativePath, byte[] bytes) throws IOException {
        if (!isManagedImagePath(relativePath)) {
            throw new IOException("Caminho de imagem inválido");
        }
        File target = resolve(relativePath);
        File parent = target.getParentFile();
        if (parent == null || (!parent.exists() && !parent.mkdirs())) {
            throw new IOException("Não foi possível criar a pasta de imagens");
        }
        File temporary = new File(parent, target.getName() + ".tmp");
        FileOutputStream output = new FileOutputStream(temporary);
        try {
            output.write(bytes);
            output.flush();
            output.getFD().sync();
        } finally {
            output.close();
        }
        if (target.exists() && !target.delete()) {
            deleteQuietly(temporary);
            throw new IOException("Não foi possível substituir a imagem anterior");
        }
        if (!temporary.renameTo(target)) {
            deleteQuietly(temporary);
            throw new IOException("Não foi possível ativar a nova imagem");
        }
    }

    private File resolve(String relativePath) {
        return new File(context.getFilesDir(), relativePath);
    }

    private void requireProduct(long productId) {
        if (productId <= 0) throw new IllegalArgumentException("Produto inválido");
        if (repository.findById(productId) == null) {
            throw new IllegalArgumentException("Produto não encontrado");
        }
    }

    private void deleteQuietly(File file) {
        if (file != null && file.exists() && !file.delete()) {
            Log.w(TAG, "Não foi possível remover " + file.getAbsolutePath());
        }
    }
}
