package com.nexbytes.wpfacturaciondemo.catalogo;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.os.Build;
import android.os.Looper;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;

/** Miniaturas acotadas, en color y con proporciones; no convierte el archivo para publicacion. */
public final class CatalogoImagenProcesador implements CatalogoPreparacionRepository.Verificador {
    private static final int LADO = 480, LADO_PUBLICACION = 800;
    private static final int OBJETIVO_BYTES = 100 * 1024, MAX_PUBLICACION_BYTES = 300 * 1024; // limite del Worker
    @Override public void verificar(File foto) throws IOException {
        Bitmap bitmap = miniatura(foto);
        bitmap.recycle();
    }
    public Bitmap miniatura(File foto) throws IOException { return decodificar(foto, LADO); }

    /** WebP de hasta 800 px y ~100 KB para publicar; el original privado no se modifica. */
    public byte[] comprimirWebp(File foto) throws IOException {
        Bitmap bitmap = decodificar(foto, LADO_PUBLICACION);
        try {
            Bitmap.CompressFormat formato = Build.VERSION.SDK_INT >= 30
                    ? Bitmap.CompressFormat.WEBP_LOSSY : Bitmap.CompressFormat.WEBP;
            byte[] resultado = null;
            for (int calidad = 85; calidad >= 40; calidad -= 15) {
                ByteArrayOutputStream salida = new ByteArrayOutputStream();
                if (!bitmap.compress(formato, calidad, salida)) throw new IOException("No se pudo comprimir la fotografia");
                resultado = salida.toByteArray();
                if (resultado.length <= OBJETIVO_BYTES) break;
            }
            if (resultado == null || resultado.length > MAX_PUBLICACION_BYTES) {
                throw new IOException("La fotografia sigue muy pesada tras comprimir");
            }
            return resultado;
        } finally { bitmap.recycle(); }
    }

    private Bitmap decodificar(File foto, int lado) throws IOException {
        if (Looper.myLooper() == Looper.getMainLooper()) throw new IOException("Procesamiento fuera del hilo principal requerido");
        BitmapFactory.Options limites = new BitmapFactory.Options();
        limites.inJustDecodeBounds = true;
        BitmapFactory.decodeFile(foto.getAbsolutePath(), limites);
        if (limites.outWidth <= 0 || limites.outHeight <= 0
                || (long) limites.outWidth * limites.outHeight > 100_000_000L
                || !("image/jpeg".equals(limites.outMimeType) || "image/png".equals(limites.outMimeType))) {
            throw new IOException("Fotografia JPG o PNG invalida o demasiado grande");
        }
        try {
            if (Build.VERSION.SDK_INT >= 28) {
                return ImageDecoder.decodeBitmap(ImageDecoder.createSource(foto), (decoder, info, source) -> {
                    int w = info.getSize().getWidth(), h = info.getSize().getHeight();
                    double factor = Math.min(1.0, (double) lado / Math.max(w, h));
                    decoder.setTargetSize(Math.max(1, (int) (w * factor)), Math.max(1, (int) (h * factor)));
                    decoder.setAllocator(ImageDecoder.ALLOCATOR_SOFTWARE);
                    decoder.setOnPartialImageListener(error -> false);
                });
            }
            BitmapFactory.Options opciones = new BitmapFactory.Options();
            opciones.inSampleSize = 1;
            while (Math.max(limites.outWidth, limites.outHeight) / opciones.inSampleSize > lado * 2) opciones.inSampleSize *= 2;
            Bitmap b = BitmapFactory.decodeFile(foto.getAbsolutePath(), opciones);
            if (b == null) throw new IOException("Fotografia danada");
            Matrix matriz = new Matrix();
            try {
                int o = new ExifInterface(foto.getAbsolutePath()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 1);
                switch (o) {
                    case 2: matriz.setScale(-1, 1); break;
                    case 3: matriz.setRotate(180); break;
                    case 4: matriz.setScale(1, -1); break;
                    case 5: matriz.setRotate(90); matriz.postScale(-1, 1); break;
                    case 6: matriz.setRotate(90); break;
                    case 7: matriz.setRotate(270); matriz.postScale(-1, 1); break;
                    case 8: matriz.setRotate(270); break;
                    default: break;
                }
            } catch (IOException ignorada) { /* PNG sin EXIF: mantener proporcion. */ }
            Bitmap orientada = Bitmap.createBitmap(b, 0, 0, b.getWidth(), b.getHeight(), matriz, true);
            if (orientada != b) b.recycle();
            double factor = Math.min(1.0, (double) lado / Math.max(orientada.getWidth(), orientada.getHeight()));
            Bitmap finalBitmap = Bitmap.createScaledBitmap(orientada, Math.max(1, (int) (orientada.getWidth() * factor)),
                    Math.max(1, (int) (orientada.getHeight() * factor)), true);
            if (finalBitmap != orientada) orientada.recycle();
            return finalBitmap;
        } catch (OutOfMemoryError | RuntimeException e) { throw new IOException("No se pudo procesar la fotografia", e); }
    }
}
