package com.nexbytes.wpfacturaciondemo.catalogo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFormatoImagen.Formato;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class CatalogoFormatoImagenTest {
    @Rule public TemporaryFolder temporal = new TemporaryFolder();

    private static byte[] ftyp(String marca) {
        byte[] b = new byte[12];
        b[3] = 24;
        System.arraycopy("ftyp".getBytes(StandardCharsets.ISO_8859_1), 0, b, 4, 4);
        System.arraycopy(marca.getBytes(StandardCharsets.ISO_8859_1), 0, b, 8, 4);
        return b;
    }

    @Test public void detectaJpg() {
        byte[] b = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE1, 0, 0, 0, 0, 0, 0, 0, 0};
        assertEquals(Formato.JPG, CatalogoFormatoImagen.detectar(b, b.length));
    }

    @Test public void detectaPng() {
        byte[] b = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0};
        assertEquals(Formato.PNG, CatalogoFormatoImagen.detectar(b, b.length));
    }

    @Test public void detectaLasCuatroMarcasHeic() {
        for (String marca : new String[]{"heic", "heix", "mif1", "msf1"}) {
            assertEquals(marca, Formato.HEIC, CatalogoFormatoImagen.detectar(ftyp(marca), 12));
        }
    }

    @Test public void rechazaOtrasMarcasFtypCabecerasCortasYOtrosFormatos() {
        assertNull(CatalogoFormatoImagen.detectar(ftyp("mp42"), 12));
        assertNull(CatalogoFormatoImagen.detectar(ftyp("heic"), 11));
        assertNull(CatalogoFormatoImagen.detectar(new byte[12], 12));
        assertNull(CatalogoFormatoImagen.detectar("GIF89a......".getBytes(StandardCharsets.ISO_8859_1), 12));
        assertNull(CatalogoFormatoImagen.detectar(new byte[0], 0));
    }

    @Test public void leeLaCabeceraDesdeArchivo() throws IOException {
        File f = temporal.newFile();
        Files.write(f.toPath(), ftyp("heix"));
        assertEquals(Formato.HEIC, CatalogoFormatoImagen.detectar(f));
        assertNull(CatalogoFormatoImagen.detectar(temporal.newFile()));
    }
}
