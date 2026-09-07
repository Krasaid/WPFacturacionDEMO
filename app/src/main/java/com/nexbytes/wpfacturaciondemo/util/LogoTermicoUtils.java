package com.nexbytes.wpfacturaciondemo.util;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.net.Uri;
import android.util.Base64;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;

public class LogoTermicoUtils {

    private static final int ANCHO_IMPRESORA = 384;   // 58mm; para 80mm son 576
    private static final int ALTO_MAXIMO = 200;

    public static Bitmap procesar(Context context, Uri uri, int umbral) throws IOException {
        InputStream is = context.getContentResolver().openInputStream(uri);
        Bitmap original = BitmapFactory.decodeStream(is);
        if (is != null) is.close();
        if (original == null) throw new IOException("No se pudo leer la imagen");

        int nuevoAlto = (int) (original.getHeight() * (ANCHO_IMPRESORA / (float) original.getWidth()));
        if (nuevoAlto > ALTO_MAXIMO) {
            nuevoAlto = ALTO_MAXIMO;
        }
        Bitmap escalada = Bitmap.createScaledBitmap(original, ANCHO_IMPRESORA, nuevoAlto, true);

        Bitmap mono = Bitmap.createBitmap(escalada.getWidth(), escalada.getHeight(), Bitmap.Config.ARGB_8888);
        for (int y = 0; y < escalada.getHeight(); y++) {
            for (int x = 0; x < escalada.getWidth(); x++) {
                int pixel = escalada.getPixel(x, y);
                int alpha = Color.alpha(pixel);
                int luminancia = alpha < 128 ? 255 :
                        (int) (0.299 * Color.red(pixel) + 0.587 * Color.green(pixel) + 0.114 * Color.blue(pixel));
                mono.setPixel(x, y, luminancia < umbral ? Color.BLACK : Color.WHITE);
            }
        }
        return mono;
    }

    public static byte[] aComandoEscPos(Bitmap bitmap) {
        int ancho = bitmap.getWidth();
        int alto = bitmap.getHeight();
        int bytesPorFila = (ancho + 7) / 8;

        ByteArrayOutputStream out = new ByteArrayOutputStream();

        out.write(0x1D); out.write(0x76); out.write(0x30); out.write(0x00);
        out.write(bytesPorFila & 0xFF);
        out.write((bytesPorFila >> 8) & 0xFF);
        out.write(alto & 0xFF);
        out.write((alto >> 8) & 0xFF);

        for (int y = 0; y < alto; y++) {
            for (int bx = 0; bx < bytesPorFila; bx++) {
                int b = 0;
                for (int bit = 0; bit < 8; bit++) {
                    int x = bx * 8 + bit;
                    if (x < ancho && bitmap.getPixel(x, y) == Color.BLACK) {
                        b |= (0x80 >> bit);
                    }
                }
                out.write(b);
            }
        }
        return out.toByteArray();
    }

    public static String aBase64(Bitmap bitmap) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        bitmap.compress(Bitmap.CompressFormat.PNG, 100, out);
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
    }

    public static Bitmap desdeBase64(String base64) {
        if (base64 == null || base64.isEmpty()) return null;
        byte[] bytes = Base64.decode(base64, Base64.NO_WRAP);
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.length);
    }
}