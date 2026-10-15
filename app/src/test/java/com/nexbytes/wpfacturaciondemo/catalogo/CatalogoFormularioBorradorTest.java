package com.nexbytes.wpfacturaciondemo.catalogo;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Arrays;
import java.util.Collections;

import static org.junit.Assert.*;

public class CatalogoFormularioBorradorTest {
    private CatalogoFormularioBorrador sinPreparar(String id) {
        return CatalogoFormularioBorrador.desde(new FilaCatalogo(new ProductoMaestroCatalogo(id, "Nombre maestro", true), null, true));
    }
    private CatalogoFormularioBorrador existente(boolean activo) throws Exception {
        ProductoPublico publico = CatalogoDocumentoMapper.mapearPublico(CatalogoPruebasDatos.publico("01", activo));
        return CatalogoFormularioBorrador.desde(new FilaCatalogo(new ProductoMaestroCatalogo("01", "No sobrescribir", true), publico, true));
    }
    private boolean error(CatalogoFormularioBorrador borrador, String campo) {
        return borrador.validar().stream().anyMatch(e -> e.startsWith(campo + ":"));
    }

    @Test public void idsLiteralesSeConservanYSeDiferencian() {
        assertEquals("01", sinPreparar("01").getId());
        assertEquals("1", sinPreparar("1").getId());
        assertNotEquals(sinPreparar("01").getId(), sinPreparar("1").getId());
        assertEquals(" 01 ", sinPreparar(" 01 ").getId());
    }
    @Test public void sinPrepararPrecargaSoloNombreMaestroYMetadatosLocales() {
        CatalogoFormularioBorrador b = sinPreparar("01");
        assertEquals("Nombre maestro", b.getTexto("nombre"));
        assertEquals("", b.getTexto("busqueda"));
        assertEquals("", b.getTexto("categoria"));
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, b.getEstadoEditorial());
        assertFalse(b.isActivo());
        assertNull(b.getActualizado());
        assertFalse(b.tieneCambios());
    }
    @Test public void existenteConservaLosOnceCamposSinReemplazarConMaestro() throws Exception {
        CatalogoFormularioBorrador b = existente(true);
        assertEquals("Producto de prueba", b.getTexto("nombre"));
        assertEquals("producto de prueba", b.getTexto("busqueda"));
        assertEquals("Cables", b.getTexto("categoria"));
        assertEquals("Marca local", b.getTexto("marca"));
        assertEquals(Arrays.asList("USB-C", "USB-A"), b.getConectores());
        assertEquals("imagenes/prueba.webp", b.getTexto("imagen"));
        assertEquals("agotado", b.getTexto("disponibilidad"));
        assertTrue(b.isDestacado());
        assertTrue(b.isActivo());
        assertEquals("2.75", b.getTexto("orden"));
        assertEquals(100L, b.getActualizado().getSeconds());
        assertEquals(123, b.getActualizado().getNanoseconds());
        assertTrue(b.validar().isEmpty());
    }
    @Test public void preparadoConservaActivoFalseYPublicadoAgotadoConservaActivoTrue() throws Exception {
        assertEquals(FilaCatalogo.Estado.PREPARADO, existente(false).getEstadoEditorial());
        CatalogoFormularioBorrador publicado = existente(true);
        publicado.editarTexto("disponibilidad", "disponible");
        assertEquals(FilaCatalogo.Estado.PUBLICADO, publicado.getEstadoEditorial());
        assertTrue(publicado.isActivo());
    }
    @Test public void noSePreparaUnaFilaNoVerificada() {
        assertThrows(IllegalArgumentException.class, () -> CatalogoFormularioBorrador.desde(
                FilaCatalogo.noVerificable(new ProductoMaestroCatalogo("01", "Maestro", true))));
    }
    @Test public void categoriaExistenteFueraDeSugerenciasSeConservaYEsEditable() throws Exception {
        java.util.Map<String, Object> datos = CatalogoPruebasDatos.datosPublicos(false);
        datos.put("categoria", "Categoría antigua personalizada");
        ProductoPublico p = CatalogoDocumentoMapper.mapearPublico(CatalogoPruebasDatos.documento("01", datos));
        CatalogoFormularioBorrador b = CatalogoFormularioBorrador.desde(new FilaCatalogo(
                new ProductoMaestroCatalogo("01", "Maestro", true), p, true));
        assertEquals("Categoría antigua personalizada", b.getTexto("categoria"));
        assertTrue(b.validar().isEmpty());
        b.editarTexto("categoria", "Otra categoría");
        assertEquals("Otra categoría", b.getTexto("categoria"));
    }
    @Test public void validadorExistenteDetectaNombreCategoriaYDisponibilidadInvalidos() throws Exception {
        CatalogoFormularioBorrador b = existente(false);
        b.editarTexto("nombre", "\u2003\u00a0");
        b.editarTexto("categoria", "  ");
        b.editarTexto("disponibilidad", "pendiente");
        assertTrue(error(b, "nombre"));
        assertTrue(error(b, "categoria"));
        assertTrue(error(b, "disponibilidad"));
    }
    @Test public void marcaBusquedaEImagenPuedenEstarVaciasEnPreparacionLocal() throws Exception {
        CatalogoFormularioBorrador b = existente(false);
        for (String clave : new String[]{"marca", "busqueda", "imagen"}) b.editarTexto(clave, "");
        assertTrue(b.validar().isEmpty());
    }
    @Test public void ordenPermiteDecimalesPositivosNegativosYCero() throws Exception {
        CatalogoFormularioBorrador b = existente(false);
        for (String valor : new String[]{"1.75", "-2.5", "0", "2,75"}) {
            b.editarTexto("orden", valor);
            assertFalse(error(b, "orden"));
        }
    }
    @Test public void ordenRechazaNaNInfinitosYTextoNoNumericoSinBorrarLaEntrada() throws Exception {
        CatalogoFormularioBorrador b = existente(false);
        for (String valor : new String[]{"NaN", "Infinity", "-Infinity", "abc", "", "1.2.3"}) {
            b.editarTexto("orden", valor);
            assertTrue(error(b, "orden"));
            assertEquals(valor, b.getTexto("orden"));
        }
    }
    @Test public void conectoresSeAgreganYQuitanComoListaSinSepararComas() {
        CatalogoFormularioBorrador b = sinPreparar("01");
        b.agregarConector("USB-C, USB-A");
        b.agregarConector("Jack 3.5 mm");
        assertEquals(Arrays.asList("USB-C, USB-A", "Jack 3.5 mm"), b.getConectores());
        b.quitarConector(0);
        assertEquals(Collections.singletonList("Jack 3.5 mm"), b.getConectores());
    }
    @Test public void conectorVacioONullSeRechazaSinCambiarLaLista() {
        CatalogoFormularioBorrador b = sinPreparar("01");
        for (String valor : new String[]{null, "", " \t", "\u00a0"}) {
            assertThrows(IllegalArgumentException.class, () -> b.agregarConector(valor));
        }
        assertTrue(b.getConectores().isEmpty());
    }
    @Test public void listaDeConectoresNoSePuedeMutarExternamente() {
        assertThrows(UnsupportedOperationException.class, () -> sinPreparar("01").getConectores().add("USB"));
    }
    @Test public void cambiosLocalesYReversionSeDetectan() throws Exception {
        CatalogoFormularioBorrador b = existente(false);
        assertFalse(b.tieneCambios());
        b.editarTexto("nombre", "Otro");
        assertTrue(b.tieneCambios());
        b.editarTexto("nombre", "Producto de prueba");
        assertFalse(b.tieneCambios());
        b.editarDestacado(false);
        assertTrue(b.tieneCambios());
        b.editarDestacado(true);
        b.agregarConector("HDMI");
        assertTrue(b.tieneCambios());
        b.quitarConector(2);
        assertFalse(b.tieneCambios());
    }
    @Test public void idActivoFechaYCamposFinancierosNoSonEditables() throws Exception {
        CatalogoFormularioBorrador b = existente(true);
        for (String campo : new String[]{"id", "activo", "actualizado", "precio", "stock", "cantidad"}) {
            assertThrows(IllegalArgumentException.class, () -> b.editarTexto(campo, "otro"));
        }
        b.editarTexto("nombre", "Otro");
        assertEquals("01", b.getId());
        assertTrue(b.isActivo());
        assertEquals(100L, b.getActualizado().getSeconds());
    }
    @Test public void imagenInvalidaSeMuestraComoErrorSinCorregirLaEntrada() throws Exception {
        CatalogoFormularioBorrador b = existente(false);
        b.editarTexto("imagen", "http://ejemplo.test/imagen.jpg");
        assertTrue(error(b, "imagen"));
        assertEquals("http://ejemplo.test/imagen.jpg", b.getTexto("imagen"));
    }
    @Test public void serializacionDeRecreacionConservaTodosLosCambiosYLaLineaBase() throws Exception {
        CatalogoFormularioBorrador b = existente(true);
        b.editarTexto("nombre", "Nombre local");
        b.editarTexto("orden", "texto pendiente");
        b.editarTexto("categoria", "Nueva categoría");
        b.editarDestacado(false);
        b.agregarConector("HDMI");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        new ObjectOutputStream(bytes).writeObject(b);
        CatalogoFormularioBorrador restaurado = (CatalogoFormularioBorrador) new ObjectInputStream(
                new ByteArrayInputStream(bytes.toByteArray())).readObject();
        assertEquals("01", restaurado.getId());
        assertEquals("Nombre local", restaurado.getTexto("nombre"));
        assertEquals("texto pendiente", restaurado.getTexto("orden"));
        assertEquals("Nueva categoría", restaurado.getTexto("categoria"));
        assertFalse(restaurado.isDestacado());
        assertEquals(Arrays.asList("USB-C", "USB-A", "HDMI"), restaurado.getConectores());
        assertTrue(restaurado.isActivo());
        assertEquals(b.getActualizado(), restaurado.getActualizado());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, restaurado.getEstadoEditorial());
        assertTrue(restaurado.tieneCambios());
        assertTrue(error(restaurado, "orden"));
    }
}
