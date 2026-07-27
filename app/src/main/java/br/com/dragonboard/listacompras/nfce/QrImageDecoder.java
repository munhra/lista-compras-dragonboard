package br.com.dragonboard.listacompras.nfce;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import com.google.zxing.BinaryBitmap;
import com.google.zxing.DecodeHintType;
import com.google.zxing.FormatException;
import com.google.zxing.NotFoundException;
import com.google.zxing.RGBLuminanceSource;
import com.google.zxing.Result;
import com.google.zxing.ChecksumException;
import com.google.zxing.common.HybridBinarizer;
import com.google.zxing.qrcode.QRCodeReader;

import java.util.EnumMap;
import java.util.Map;

public final class QrImageDecoder {
    private static final int MAX_DIMENSION = 1800;

    public String decode(String imagePath) {
        BitmapFactory.Options bounds = new BitmapFactory.Options();
        bounds.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(imagePath, bounds);
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) {
            throw new IllegalArgumentException("Arquivo enviado não é uma imagem válida");
        }

        int sampleSize = 1;
        while (bounds.outWidth / sampleSize > MAX_DIMENSION ||
                bounds.outHeight / sampleSize > MAX_DIMENSION) {
            sampleSize *= 2;
        }
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inSampleSize = sampleSize;
        options.inPreferredConfig = Bitmap.Config.ARGB_8888;
        Bitmap bitmap = BitmapFactory.decodeFile(imagePath, options);
        if (bitmap == null) throw new IllegalArgumentException("Não foi possível abrir a imagem");
        try {
            int width = bitmap.getWidth();
            int height = bitmap.getHeight();
            int[] pixels = new int[width * height];
            bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
            BinaryBitmap binary = new BinaryBitmap(new HybridBinarizer(
                    new RGBLuminanceSource(width, height, pixels)));
            Map<DecodeHintType, Object> hints =
                    new EnumMap<DecodeHintType, Object>(DecodeHintType.class);
            hints.put(DecodeHintType.TRY_HARDER, Boolean.TRUE);
            hints.put(DecodeHintType.ALSO_INVERTED, Boolean.TRUE);
            try {
                Result result = new QRCodeReader().decode(binary, hints);
                return result.getText();
            } catch (NotFoundException error) {
                throw new IllegalArgumentException(
                        "QR Code não encontrado. Aproxime a câmera e evite reflexos.", error);
            } catch (ChecksumException error) {
                throw new IllegalArgumentException("QR Code danificado ou ilegível", error);
            } catch (FormatException error) {
                throw new IllegalArgumentException("Formato de QR Code inválido", error);
            }
        } finally {
            bitmap.recycle();
        }
    }
}
