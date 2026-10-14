package com.nexbytes.wpfacturaciondemo.catalogo;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

/** Detecta el formato por la cabecera del archivo, sin depender de la extension ni del MIME. */
public final class CatalogoFormatoImagen {
    public enum Formato { JPG, PNG, HEIC }

    /** Bytes suficientes para JPG (3), PNG (8) y la marca ftyp de HEIC/HEIF (12). */
    public static final int BYTES_CABECERA = 12;
    private static final String[] MARCAS_HEIC = {"heic", "heix", "mif1", "msf1"};
    private static final int[] FIRMA_PNG = {0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

    private CatalogoFormatoImagen() { }

    /** @return el formato reconocido o null si la cabecera no corresponde a JPG, PNG ni HEIC/HEIF. */
    public static Formato detectar(byte[] cabecera, int longitud) {
        int n = Math.min(longitud, cabecera.length);
        if (n >= 3 && (cabecera[0] & 0xFF) == 0xFF && (cabecera[1] & 0xFF) == 0xD8 && (cabecera[2] & 0xFF) == 0xFF) {
            return Formato.JPG;
        }
        if (n >= FIRMA_PNG.length) {
            boolean coincide = true;
            for (int i = 0; i < FIRMA_PNG.length && coincide; i++) coincide = (cabecera[i] & 0xFF) == FIRMA_PNG[i];
            if (coincide) return Formato.PNG;
        }
        if (n >= 12 && "ftyp".equals(new String(cabecera, 4, 4, StandardCharsets.ISO_8859_1))) {
            String marca = new String(cabecera, 8, 4, StandardCharsets.ISO_8859_1);
            for (String valida : MARCAS_HEIC) if (valida.equals(marca)) return Formato.HEIC;
        }
        return null;
    }

    public static Formato detectar(File archivo) throws IOException {
        byte[] cabecera = new byte[BYTES_CABECERA];
        int leidos = 0;
        try (InputStream in = new FileInputStream(archivo)) {
            int n;
            while (leidos < cabecera.length && (n = in.read(cabecera, leidos, cabecera.length - leidos)) > 0) leidos += n;
        }
        return detectar(cabecera, leidos);
    }
}
