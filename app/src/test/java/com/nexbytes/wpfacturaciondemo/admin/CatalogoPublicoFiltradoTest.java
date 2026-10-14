package com.nexbytes.wpfacturaciondemo.admin;

import com.nexbytes.wpfacturaciondemo.admin.CatalogoPublicoAdapter.FiltradoLocal;
import com.nexbytes.wpfacturaciondemo.admin.CatalogoPublicoAdapter.FiltradoLocal.Filtro;
import com.nexbytes.wpfacturaciondemo.admin.CatalogoPublicoAdapter.FiltradoLocal.Resultado;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoValidador;
import com.nexbytes.wpfacturaciondemo.catalogo.FilaCatalogo;
import com.nexbytes.wpfacturaciondemo.catalogo.ProductoMaestroCatalogo;
import com.nexbytes.wpfacturaciondemo.catalogo.ProductoPublico;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

/** Ejecuta solo las clases Java locales anidadas; no crea fragments ni vistas Android. */
public class CatalogoPublicoFiltradoTest {
    private final List<FilaCatalogo> demo = CatalogoPublicoFragment.DatosDemo.crear();

    @Test public void todosMantieneLosCincoIdsLiterales() {
        assertIds(consultar("", Filtro.TODOS), "01", "1", "4", "99", "5");
    }

    @Test public void buscar01NoDevuelve1() {
        Resultado resultado = consultar("01", Filtro.TODOS);
        assertIds(resultado, "01");
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, resultado.getFilas().get(0).getEstado());
    }

    @Test public void buscar1NoDevuelve01() {
        Resultado resultado = consultar("1", Filtro.TODOS);
        assertIds(resultado, "1");
        assertEquals(FilaCatalogo.Estado.PREPARADO, resultado.getFilas().get(0).getEstado());
    }

    @Test public void noInterpretaElIdComoNumero() {
        assertTrue(consultar("0001", Filtro.TODOS).sinResultados());
        assertTrue(consultar("1.0", Filtro.TODOS).sinResultados());
    }

    @Test public void buscarNombreDevuelveElProductoEsperado() {
        assertIds(consultar("Cable Tipo C", Filtro.TODOS), "4");
    }

    @Test public void nombreIgnoraMayusculasYAcentos() {
        assertIds(consultar("CARGADOR PORTATIL", Filtro.TODOS), "1");
        assertIds(consultar("BATERIA", Filtro.TODOS), "5");
        assertIds(consultar("inalambricos", Filtro.TODOS), "99");
    }

    @Test public void nombreAceptaAcentosDescompuestos() {
        assertIds(consultar("bateri\u0301a", Filtro.TODOS), "5");
    }

    @Test public void preparadosExcluyePublicados() {
        assertIds(consultar("", Filtro.PREPARADOS), "1");
    }

    @Test public void publicadosExcluyePreparados() {
        assertIds(consultar("", Filtro.PUBLICADOS), "4", "5");
    }

    @Test public void agotadoSiguePublicadoYVisible() {
        Resultado resultado = consultar("5", Filtro.PUBLICADOS);
        assertIds(resultado, "5");
        FilaCatalogo fila = resultado.getFilas().get(0);
        assertEquals("agotado", fila.getPublico().getDisponibilidad());
        assertTrue(fila.getPublico().isActivo());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, fila.getEstado());
    }

    @Test public void noVerificableNoSeConvierteEnSinPreparar() {
        Resultado resultado = consultar("99", Filtro.TODOS);
        assertIds(resultado, "99");
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, resultado.getFilas().get(0).getEstado());
        assertIds(consultar("", Filtro.SIN_PREPARAR), "01");
        assertTrue(consultar("99", Filtro.SIN_PREPARAR).sinResultados());
        assertTrue(consultar("99", Filtro.PREPARADOS).sinResultados());
        assertTrue(consultar("99", Filtro.PUBLICADOS).sinResultados());
    }

    @Test public void sinCoincidenciasActivaEstadoLocalSinResultados() {
        Resultado resultado = consultar("producto inexistente", Filtro.TODOS);
        assertTrue(resultado.sinResultados());
        assertEquals(0, resultado.getVisibles());
        assertEquals(5, resultado.getTotal());
        assertTrue(resultado.getFilas().isEmpty());
    }

    @Test public void resultadosNoActivanEstadoVacio() {
        assertFalse(consultar("", Filtro.TODOS).sinResultados());
    }

    @Test public void busquedaYFiltroSeCombinan() {
        assertIds(consultar("portatil", Filtro.PREPARADOS), "1");
        assertTrue(consultar("portatil", Filtro.PUBLICADOS).sinResultados());
        assertIds(consultar("bateria", Filtro.PUBLICADOS), "5");
    }

    @Test public void contadorRepresentaVisiblesYTotalDemo() {
        Resultado resultado = consultar("", Filtro.PUBLICADOS);
        assertEquals(2, resultado.getVisibles());
        assertEquals(5, resultado.getTotal());
    }

    @Test public void busquedaEnBlancoNoRestringeElFiltro() {
        assertIds(consultar(" \t", Filtro.PREPARADOS), "1");
        assertIds(consultar(null, Filtro.SIN_PREPARAR), "01");
    }

    @Test public void compararIdIgnoraCasoPeroNoModificaSuValor() {
        List<FilaCatalogo> origen = Collections.singletonList(new FilaCatalogo(
                new ProductoMaestroCatalogo("Ab-01", "DEMO · Ejemplo", true), null, true));
        assertIds(FiltradoLocal.aplicar(origen, "ab-01", Filtro.TODOS), "Ab-01");
    }

    @Test public void idsNoPierdenEspaciosNiAcentos() {
        List<FilaCatalogo> origen = Arrays.asList(
                new FilaCatalogo(new ProductoMaestroCatalogo(" 01 ", "DEMO · Ejemplo", true), null, true),
                new FilaCatalogo(new ProductoMaestroCatalogo("Á1", "DEMO · Otro", true), null, true));
        assertTrue(FiltradoLocal.aplicar(origen, "01", Filtro.TODOS).sinResultados());
        assertTrue(FiltradoLocal.aplicar(origen, "A1", Filtro.TODOS).sinResultados());
        assertIds(FiltradoLocal.aplicar(origen, " 01 ", Filtro.TODOS), " 01 ");
    }

    @Test public void encuentraNombreMaestroYNombrePublicoEditado() {
        ProductoMaestroCatalogo maestro = new ProductoMaestroCatalogo("X", "DEMO · Nombre original", true);
        ProductoPublico publico = new ProductoPublico("X", "DEMO · Nombre público", "", "DEMO", "",
                Collections.emptyList(), "", "disponible", false, false, 0.0, null);
        List<FilaCatalogo> origen = Collections.singletonList(new FilaCatalogo(maestro, publico, true));
        assertIds(FiltradoLocal.aplicar(origen, "original", Filtro.PREPARADOS), "X");
        assertIds(FiltradoLocal.aplicar(origen, "publico", Filtro.PREPARADOS), "X");
    }

    @Test public void filtrarNoModificaDatosNiOrdenOriginal() {
        FilaCatalogo original = demo.get(0);
        assertSame(original, consultar("01", Filtro.TODOS).getFilas().get(0));
        consultar("", Filtro.PUBLICADOS);
        assertIds(consultar("", Filtro.TODOS), "01", "1", "4", "99", "5");
    }

    @Test public void ejemplosSonDemoYLosModelosPublicosSonValidosLocalmente() {
        for (FilaCatalogo fila : demo) {
            assertTrue(fila.getMaestro().getNombre().startsWith("DEMO"));
            assertTrue(CatalogoValidador.validarProductoMaestro(fila.getMaestro()).isEmpty());
            if (fila.getPublico() != null) {
                assertTrue(fila.getPublico().getNombre().startsWith("DEMO"));
                assertTrue(CatalogoValidador.validarProductoPublico(fila.getPublico()).isEmpty());
                assertNull(fila.getPublico().getActualizado());
                assertEquals(fila.getMaestro().getId(), fila.getPublico().getId());
            }
        }
        assertTrue(demo.get(2).getPublico().isDestacado());
    }

    private Resultado consultar(String texto, Filtro filtro) {
        return FiltradoLocal.aplicar(demo, texto, filtro);
    }

    private static void assertIds(Resultado resultado, String... esperados) {
        assertEquals(Arrays.asList(esperados), resultado.getFilas().stream()
                .map(fila -> fila.getMaestro().getId()).collect(Collectors.toList()));
    }
}
