package com.nexbytes.wpfacturaciondemo.catalogo;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.*;

public class FilaCatalogoTest {
    @Test public void publicoInactivoProducePreparado() {
        assertEquals(FilaCatalogo.Estado.PREPARADO,
                new FilaCatalogo(maestro(), publico(false, "disponible"), true).getEstado());
    }

    @Test public void publicoActivoProducePublicado() {
        assertEquals(FilaCatalogo.Estado.PUBLICADO,
                new FilaCatalogo(maestro(), publico(true, "disponible"), true).getEstado());
    }

    @Test public void ausenciaVerificadaProduceSinPreparar() {
        FilaCatalogo fila = new FilaCatalogo(maestro(), null, true);
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, fila.getEstado());
        assertTrue(fila.isVerificado());
        assertNull(fila.getPublico());
    }

    @Test public void noVerificableSeRepresentaExplicitamente() {
        FilaCatalogo fila = FilaCatalogo.noVerificable(maestro());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila.getEstado());
        assertFalse(fila.isVerificado());
    }

    @Test public void datosLocalesSinVerificarNoImplicanPublicacionConfirmada() {
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE,
                new FilaCatalogo(maestro(), publico(true, "disponible"), false).getEstado());
    }

    @Test public void productoPublicadoAgotadoSiguePublicado() {
        assertEquals(FilaCatalogo.Estado.PUBLICADO,
                new FilaCatalogo(maestro(), publico(true, "agotado"), true).getEstado());
    }

    @Test public void maestroInactivoNoDeterminaEstadoEditorial() {
        assertEquals(FilaCatalogo.Estado.PUBLICADO,
                new FilaCatalogo(new ProductoMaestroCatalogo("01", "Cable", false),
                        publico(true, "agotado"), true).getEstado());
    }

    @Test(expected = IllegalArgumentException.class)
    public void noSeUnenMaestro01YPublico1() {
        ProductoPublico distinto = new ProductoPublico("1", "Cable", "", "Cables", "",
                Collections.emptyList(), "", "disponible", false, true, 0, null);
        new FilaCatalogo(maestro(), distinto, true);
    }

    private static ProductoMaestroCatalogo maestro() {
        return new ProductoMaestroCatalogo("01", "Cable", true);
    }

    private static ProductoPublico publico(boolean activo, String disponibilidad) {
        return new ProductoPublico("01", "Cable", "", "Cables", "",
                Collections.emptyList(), "", disponibilidad, false, activo, 0, null);
    }
}
