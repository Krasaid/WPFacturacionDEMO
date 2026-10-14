package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.Exclude;

import org.junit.Test;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Set;
import java.util.TreeSet;

import static org.junit.Assert.*;

public class CatalogoModelosTest {
    @Test public void idConCeroInicialSeConservaEnAmbosModelos() {
        assertEquals("01", new ProductoMaestroCatalogo("01", "Cable", true).getId());
        assertEquals("01", publico("01", Collections.emptyList()).getId());
    }

    @Test public void idSinCeroInicialSeConservaEnAmbosModelos() {
        assertEquals("1", new ProductoMaestroCatalogo("1", "Cable", true).getId());
        assertEquals("1", publico("1", Collections.emptyList()).getId());
    }

    @Test public void idsConYSinCeroInicialSonDiferentes() {
        assertNotEquals(new ProductoMaestroCatalogo("01", "Cable", true).getId(),
                new ProductoMaestroCatalogo("1", "Cable", true).getId());
        assertNotEquals(publico("01", Collections.emptyList()).getId(),
                publico("1", Collections.emptyList()).getId());
    }

    @Test public void idNoSeRecortaNiNormaliza() {
        ProductoMaestroCatalogo maestro = new ProductoMaestroCatalogo(" 01 ", "Cable", true);
        ProductoPublico publico = publico(" 01 ", Collections.emptyList());
        assertEquals(" 01 ", maestro.getId());
        assertEquals(" 01 ", publico.getId());
        assertTrue(CatalogoValidador.validarProductoMaestro(maestro).isEmpty());
        assertTrue(CatalogoValidador.validarProductoPublico(publico).isEmpty());
    }

    @Test public void modelosSoloContienenLosCamposAutorizados() throws Exception {
        assertEquals(new TreeSet<>(Arrays.asList("id", "nombre", "activo")),
                campos(ProductoMaestroCatalogo.class));
        assertEquals(new TreeSet<>(Arrays.asList("id", "nombre", "busqueda", "categoria",
                "marca", "conectores", "imagen", "imagenes", "disponibilidad", "destacado", "activo",
                "orden", "actualizado")), campos(ProductoPublico.class));
        assertEquals(new TreeSet<>(Arrays.asList("maestro", "publico", "verificado", "errores")),
                campos(FilaCatalogo.class));
        assertEquals(Timestamp.class, ProductoPublico.class.getDeclaredField("actualizado").getType());
    }

    @Test public void idPublicoEstaExcluidoDeSerializacionDePropiedades() throws Exception {
        assertNotNull(ProductoPublico.class.getMethod("getId").getAnnotation(Exclude.class));
    }

    @Test public void listaDeConectoresEsUnaCopiaIndependiente() {
        ArrayList<String> originales = new ArrayList<>(Collections.singletonList("USB-C"));
        ProductoPublico producto = publico("4", originales);
        originales.clear();
        assertEquals(Collections.singletonList("USB-C"), producto.getConectores());
    }

    @Test(expected = UnsupportedOperationException.class)
    public void listaDeConectoresDelModeloNoSePuedeModificar() {
        publico("4", Collections.singletonList("USB-C")).getConectores().add("USB-A");
    }

    @Test public void actualizadoPuedeSerNullSinGenerarFecha() {
        ProductoPublico producto = publico("4", Collections.emptyList());
        assertNull(producto.getActualizado());
        assertTrue(CatalogoValidador.validarProductoPublico(producto).isEmpty());
        assertNull(producto.getActualizado());
    }

    private static Set<String> campos(Class<?> tipo) {
        Set<String> nombres = new TreeSet<>();
        for (Field campo : tipo.getDeclaredFields()) nombres.add(campo.getName());
        return nombres;
    }

    private static ProductoPublico publico(String id, java.util.List<String> conectores) {
        return new ProductoPublico(id, "Cable", "cable", "Cables", "", conectores,
                "", "disponible", false, false, 1.25, null);
    }
}
