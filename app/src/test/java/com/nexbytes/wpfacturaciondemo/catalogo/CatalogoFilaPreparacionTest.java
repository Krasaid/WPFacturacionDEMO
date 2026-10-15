package com.nexbytes.wpfacturaciondemo.catalogo;

import org.junit.Test;

import java.util.Collections;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class CatalogoFilaPreparacionTest {

    private ProductoMaestroCatalogo maestro(String id) {
        return new ProductoMaestroCatalogo(id, "Nombre " + id, true);
    }

    private FilaCatalogo filaSinPreparar(String id) {
        return new FilaCatalogo(maestro(id), null, true);
    }

    private FilaCatalogo filaPublicada(String id, String nombre) {
        ProductoPublico publico = new ProductoPublico(id, nombre, nombre, "Cat", "Marca",
                Collections.emptyList(), "img", "disponible", false, true, 0.0, null);
        return new FilaCatalogo(maestro(id), publico, true);
    }

    private CatalogoPreparacion preparacion(String id, String nombre, String categoria) {
        ProductoPublico mock = new ProductoPublico(id, nombre, nombre, categoria, "Marca",
                Collections.emptyList(), "img", "disponible", false, true, 0.0, null);
        FilaCatalogo filaMock = new FilaCatalogo(maestro(id), mock, true);
        return new CatalogoPreparacion("admin_uid", CatalogoFormularioBorrador.desde(filaMock));
    }

    @Test
    public void testSinPreparacionLocal() {
        FilaCatalogo remota = filaSinPreparar("01");
        CatalogoFilaPreparacion f = new CatalogoFilaPreparacion(remota, null, null);
        
        assertEquals(CatalogoFilaPreparacion.EstadoLocal.SIN_GUARDAR, f.getEstadoLocal());
        assertFalse(f.hasCambiosLocales());
        assertEquals(0, f.getNumeroFotos());
    }

    @Test
    public void testBorradorIncompleto() {
        CatalogoPreparacion prep = preparacion("01", "", ""); // Sin nombre ni categoria
        CatalogoFilaPreparacion f = new CatalogoFilaPreparacion(filaSinPreparar("01"), prep, null);
        
        assertEquals(CatalogoFilaPreparacion.EstadoLocal.BORRADOR, f.getEstadoLocal());
        assertTrue(f.hasCambiosLocales()); // Porque publico es null en fila remota
    }

    @Test
    public void testListo() {
        CatalogoPreparacion prep = preparacion("01", "Nombre", "Cat");
        String hashValido = "a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2c3d4e5f6a1b2";
        prep.agregar(new CatalogoFotoPreparacion(hashValido));
        
        CatalogoFilaPreparacion f = new CatalogoFilaPreparacion(filaSinPreparar("01"), prep, null);
        assertEquals(CatalogoFilaPreparacion.EstadoLocal.LISTO, f.getEstadoLocal());
        assertEquals(1, f.getNumeroFotos());
        assertEquals(hashValido, f.getFotoPrincipal());
        assertTrue(f.hasCambiosLocales());
    }

    @Test
    public void testPublicadoSinPreparacionLocal() {
        CatalogoFilaPreparacion f = new CatalogoFilaPreparacion(filaPublicada("01", "Nombre"), null, null);
        assertEquals(CatalogoFilaPreparacion.EstadoLocal.SIN_GUARDAR, f.getEstadoLocal());
        assertFalse(f.hasCambiosLocales());
    }

    @Test
    public void testPublicadoConCambiosLocales() {
        CatalogoPreparacion prep = preparacion("01", "Nombre Modificado", "Cat");
        CatalogoFilaPreparacion f = new CatalogoFilaPreparacion(filaPublicada("01", "Nombre"), prep, null);
        
        assertEquals(CatalogoFilaPreparacion.EstadoLocal.BORRADOR, f.getEstadoLocal()); // Le faltan fotos
        assertTrue(f.hasCambiosLocales());
    }

    @Test
    public void testErrorLocal() {
        CatalogoFilaPreparacion f = new CatalogoFilaPreparacion(filaSinPreparar("01"), null, new java.io.IOException("Error"));
        assertEquals(CatalogoFilaPreparacion.EstadoLocal.ERROR_LOCAL, f.getEstadoLocal());
        assertFalse(f.hasCambiosLocales());
    }
}
