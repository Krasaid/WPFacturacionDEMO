package com.nexbytes.wpfacturaciondemo.catalogo;

import org.junit.Test;
import static org.junit.Assert.*;

public class CatalogoImagenReferenciaTest {
    @Test public void aceptaReferenciaVaciaDurantePreparacionLocal() { assertTrue(CatalogoImagenReferencia.esValida("")); }
    @Test public void rechazaNull() { assertFalse(CatalogoImagenReferencia.esValida(null)); }
    @Test public void aceptaUrlHttpsConRutaYParametros() { assertTrue(CatalogoImagenReferencia.esValida("https://ejemplo.test/img/a.webp?v=2")); }
    @Test public void aceptaRutasPublicasRelativasYAbsolutas() {
        assertTrue(CatalogoImagenReferencia.esValida("imagenes/cable.webp"));
        assertTrue(CatalogoImagenReferencia.esValida("/imagenes/cable.webp"));
    }
    @Test public void rechazaHttpYEsquemasLocalesOStorage() {
        for (String referencia : new String[]{"http://ejemplo.test/a", "file:///tmp/a", "content://media/a", "gs://bucket/a"}) {
            assertFalse(CatalogoImagenReferencia.esValida(referencia));
        }
    }
    @Test public void rechazaDataBase64() { assertFalse(CatalogoImagenReferencia.esValida("data:image/png;base64,AAAA")); }
    @Test public void rechazaHttpsSinHostYCredenciales() {
        assertFalse(CatalogoImagenReferencia.esValida("https:/imagen"));
        assertFalse(CatalogoImagenReferencia.esValida("https://usuario:clave@ejemplo.test/a"));
    }
    @Test public void rechazaEspaciosYRutasLocalesDeWindows() {
        assertFalse(CatalogoImagenReferencia.esValida(" imagen.png "));
        assertFalse(CatalogoImagenReferencia.esValida("C:\\imagen.png"));
    }
    @Test public void rechazaReferenciaSinProtocoloYRecorridosDeDirectorio() {
        assertFalse(CatalogoImagenReferencia.esValida("//ejemplo.test/a"));
        assertFalse(CatalogoImagenReferencia.esValida("../imagen.png"));
        assertFalse(CatalogoImagenReferencia.esValida("imagenes/%2e%2e/a"));
    }
}
