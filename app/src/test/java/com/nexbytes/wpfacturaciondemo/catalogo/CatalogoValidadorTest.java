package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.Assert.*;

public class CatalogoValidadorTest {
    @Test public void disponibleEsValida() {
        assertValido(producto("01", "Cable", "", "Cables", "", Collections.emptyList(),
                "", "disponible", false, 0, null));
    }

    @Test public void agotadoEsValidaInclusoPublicado() {
        assertValido(producto("01", "Cable", "", "Cables", "", Collections.emptyList(),
                "", "agotado", true, 0, null));
    }

    @Test public void otrasDisponibilidadesSeRechazanSinNormalizar() {
        for (String disponibilidad : Arrays.asList("pendiente", "", "Disponible", " disponible ", null)) {
            assertError("disponibilidad", conDisponibilidad(disponibilidad));
        }
    }

    @Test public void ordenDecimalEsValido() { assertValido(conOrden(1.75)); }
    @Test public void ordenNegativoFinitoNoTieneRangoArbitrario() { assertValido(conOrden(-3.25)); }
    @Test public void ordenNaNSeRechaza() { assertError("orden", conOrden(Double.NaN)); }
    @Test public void ordenInfinitoPositivoSeRechaza() { assertError("orden", conOrden(Double.POSITIVE_INFINITY)); }
    @Test public void ordenInfinitoNegativoSeRechaza() { assertError("orden", conOrden(Double.NEGATIVE_INFINITY)); }

    @Test public void conectorVacioSeRechaza() {
        assertError("conectores[0]", conConectores(Collections.singletonList("")));
    }

    @Test public void conectoresConWhitespaceSeRechazan() {
        for (String conector : Arrays.asList(" \t\n", "\u00a0", "\u2003")) {
            assertError("conectores[0]", conConectores(Collections.singletonList(conector)));
        }
    }

    @Test public void conectorNullSeRechaza() {
        assertError("conectores[1]", conConectores(Arrays.asList("USB-C", null)));
    }

    @Test public void listaNullSeRechaza() { assertError("conectores", conConectores(null)); }
    @Test public void listaVaciaEsValida() { assertValido(conConectores(Collections.emptyList())); }

    @Test public void noSeImponeCantidadMaximaDeConectores() {
        assertValido(conConectores(Collections.nCopies(100, "USB-C")));
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    @Test public void listaMalTipadaSeRechazaSinExcepcionDeConversion() {
        assertError("conectores[0]", conConectores((List) Collections.singletonList(123)));
    }

    @Test public void idNullOVacioSeRechazaEnAmbosModelos() {
        for (String id : Arrays.asList(null, "")) {
            assertError("id", producto(id, "Cable", "", "Cables", "", Collections.emptyList(),
                    "", "disponible", false, 0, null));
            assertTrue(CatalogoValidador.validarProductoMaestro(
                    new ProductoMaestroCatalogo(id, "Cable", true)).stream()
                    .anyMatch(error -> error.startsWith("id:")));
        }
    }

    @Test public void nombreNullOVacioOWhitespaceSeRechazaEnAmbosModelos() {
        for (String nombre : Arrays.asList(null, "", " \t\n", "\u00a0", "\u2003")) {
            assertError("nombre", producto("01", nombre, "", "Cables", "", Collections.emptyList(),
                    "", "disponible", false, 0, null));
            assertFalse(CatalogoValidador.validarProductoMaestro(
                    new ProductoMaestroCatalogo("01", nombre, true)).isEmpty());
        }
    }

    @Test public void categoriaNullOVaciaOWhitespaceSeRechaza() {
        for (String categoria : Arrays.asList(null, "", " \t", "\u00a0")) {
            assertError("categoria", producto("01", "Cable", "", categoria, "", Collections.emptyList(),
                    "", "disponible", false, 0, null));
        }
    }

    @Test public void busquedaNullSeRechaza() {
        assertError("busqueda", producto("01", "Cable", null, "Cables", "", Collections.emptyList(),
                "", "disponible", false, 0, null));
    }

    @Test public void marcaNullSeRechaza() {
        assertError("marca", producto("01", "Cable", "", "Cables", null, Collections.emptyList(),
                "", "disponible", false, 0, null));
    }

    @Test public void imagenNullSeRechaza() {
        assertError("imagen", producto("01", "Cable", "", "Cables", "", Collections.emptyList(),
                null, "disponible", false, 0, null));
    }

    @Test public void imagenTodaviaNoValidaFormatoDeReferencia() {
        assertValido(producto("01", "Cable", "", "Cables", "", Collections.emptyList(),
                "ruta-pendiente-de-validar", "disponible", false, 0, null));
    }

    @Test public void timestampExistenteSeConserva() {
        Timestamp actualizado = new Timestamp(100L, 0);
        ProductoPublico publico = producto("01", "Cable", "", "Cables", "", Collections.emptyList(),
                "", "disponible", false, 0, actualizado);
        assertValido(publico);
        assertSame(actualizado, publico.getActualizado());
    }

    @Test public void validadorNoRecortaNiNormalizaTextos() {
        ProductoPublico publico = producto("01", " Cable ", " Cable ", " Cables ", " Tike ",
                Collections.singletonList(" USB-C "), " imagen ", "disponible", false, 0, null);
        assertValido(publico);
        assertEquals(" Cable ", publico.getNombre());
        assertEquals(" Cable ", publico.getBusqueda());
        assertEquals(" Cables ", publico.getCategoria());
        assertEquals(" Tike ", publico.getMarca());
        assertEquals(Collections.singletonList(" USB-C "), publico.getConectores());
        assertEquals(" imagen ", publico.getImagen());
    }

    @Test public void modelosNullDevuelvenErrores() {
        assertFalse(CatalogoValidador.validarProductoPublico(null).isEmpty());
        assertFalse(CatalogoValidador.validarProductoMaestro(null).isEmpty());
    }

    @Test public void seInformanTodosLosCamposInvalidos() {
        ProductoPublico publico = producto(null, null, null, null, null, null,
                null, null, false, Double.NaN, null);
        assertEquals(9, CatalogoValidador.validarProductoPublico(publico).size());
    }

    private static void assertValido(ProductoPublico producto) {
        List<String> errores = CatalogoValidador.validarProductoPublico(producto);
        assertTrue(errores.toString(), errores.isEmpty());
    }

    private static void assertError(String campo, ProductoPublico producto) {
        List<String> errores = CatalogoValidador.validarProductoPublico(producto);
        assertTrue(errores.toString(), errores.stream().anyMatch(error -> error.startsWith(campo + ":")));
    }

    private static ProductoPublico conOrden(double orden) {
        return producto("01", "Cable", "", "Cables", "", Collections.emptyList(),
                "", "disponible", false, orden, null);
    }

    private static ProductoPublico conDisponibilidad(String disponibilidad) {
        return producto("01", "Cable", "", "Cables", "", Collections.emptyList(),
                "", disponibilidad, false, 0, null);
    }

    private static ProductoPublico conConectores(List<String> conectores) {
        return producto("01", "Cable", "", "Cables", "", conectores,
                "", "disponible", false, 0, null);
    }

    private static ProductoPublico producto(String id, String nombre, String busqueda,
                                            String categoria, String marca, List<String> conectores,
                                            String imagen, String disponibilidad, boolean activo,
                                            double orden, Timestamp actualizado) {
        return new ProductoPublico(id, nombre, busqueda, categoria, marca, conectores,
                imagen, disponibilidad, false, activo, orden, actualizado);
    }
}
