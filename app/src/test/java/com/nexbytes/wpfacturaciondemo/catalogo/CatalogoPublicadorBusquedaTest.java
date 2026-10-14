package com.nexbytes.wpfacturaciondemo.catalogo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;

public class CatalogoPublicadorBusquedaTest {
    @Test public void noRepiteMarcaYaPresenteEnElNombre() {
        assertEquals("raqueta finder hogar y varios 02", CatalogoPublicador.construirBusqueda(
                "Raqueta Finder", "Finder", "Hogar y varios", Collections.emptyList(), "02"));
    }

    @Test public void quitaAcentosIncluyeConectoresYConservaElOrden() {
        assertEquals("cable tipo c usb-c usb-a 1", CatalogoPublicador.construirBusqueda(
                "Cable Tipo C", "", "Cable", Arrays.asList("USB-C", "usb-a", "Tipo"), "1"));
        assertEquals("camara accion 7", CatalogoPublicador.construirBusqueda(
                "Cámara", "Cámara", "Acción", null, "7"));
    }

    @Test public void limitaA300CaracteresSinEspacioFinal() {
        StringBuilder largo = new StringBuilder();
        for (int i = 0; i < 100; i++) largo.append("palabra").append(i).append(' ');
        String busqueda = CatalogoPublicador.construirBusqueda(largo.toString(), "m", "c", null, "1");
        assertTrue(busqueda.length() <= 300);
        assertEquals(busqueda.trim(), busqueda);
    }
}
