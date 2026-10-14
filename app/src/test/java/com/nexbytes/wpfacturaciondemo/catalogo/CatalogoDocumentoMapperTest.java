package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoDocumentoMapper.DocumentoInvalidoException;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPruebasDatos.*;
import static org.junit.Assert.*;

public class CatalogoDocumentoMapperTest {
    @Test public void conservaIdsDistintosEnLosDosModelos() throws Exception {
        assertEquals("01", CatalogoDocumentoMapper.mapearMaestro(maestro("01", true)).getId());
        assertEquals("1", CatalogoDocumentoMapper.mapearMaestro(maestro("1", true)).getId());
        assertEquals("01", CatalogoDocumentoMapper.mapearPublico(publico("01", true)).getId());
        assertEquals("1", CatalogoDocumentoMapper.mapearPublico(publico("1", true)).getId());
    }

    @Test public void maestroSoloLeeNombreYActivoYUsaIdDelDocumento() throws Exception {
        Map<String, Object> datos = new HashMap<>();
        datos.put("nombre", "Prueba"); datos.put("activo", false);
        datos.put("id", "999"); datos.put("precio_compra", 123.0); datos.put("stock_almacen", 100L);
        Set<String> leidos = new HashSet<>();
        Documento documento = new Documento() {
            @Override public String getId() { return "01"; }
            @Override public Set<String> getCampos() { return datos.keySet(); }
            @Override public Object get(String campo) { leidos.add(campo); return datos.get(campo); }
        };
        ProductoMaestroCatalogo modelo = CatalogoDocumentoMapper.mapearMaestro(documento);
        assertEquals("01", modelo.getId());
        assertFalse(modelo.isActivo());
        assertEquals(new HashSet<>(Arrays.asList("nombre", "activo")), leidos);
    }

    @Test public void convierteExactamenteLosOnceCamposPublicos() throws Exception {
        Map<String, Object> datos = datosPublicos(false);
        ProductoPublico modelo = CatalogoDocumentoMapper.mapearPublico(documento("4", datos));
        assertEquals("4", modelo.getId());
        assertEquals(datos.get("nombre"), modelo.getNombre());
        assertEquals(datos.get("busqueda"), modelo.getBusqueda());
        assertEquals(datos.get("categoria"), modelo.getCategoria());
        assertEquals(datos.get("marca"), modelo.getMarca());
        assertEquals(datos.get("conectores"), modelo.getConectores());
        assertEquals(datos.get("imagen"), modelo.getImagen());
        assertEquals(datos.get("disponibilidad"), modelo.getDisponibilidad());
        assertTrue(modelo.isDestacado()); assertFalse(modelo.isActivo());
        assertEquals(2.75, modelo.getOrden(), 0.0);
        assertSame(datos.get("actualizado"), modelo.getActualizado());
    }

    @Test public void sinImagenesUsaLaPortadaComoUnicaImagen() throws Exception {
        ProductoPublico modelo = CatalogoDocumentoMapper.mapearPublico(documento("4", datosPublicos(true)));
        assertEquals(Collections.singletonList("imagenes/prueba.webp"), modelo.getImagenes());
    }

    @Test public void leeImagenesOpcionalesEnOrden() throws Exception {
        Map<String, Object> datos = datosPublicos(true);
        datos.put("imagenes", Arrays.asList("https://a/1.webp", "https://a/2.webp", "https://a/3.webp"));
        ProductoPublico modelo = CatalogoDocumentoMapper.mapearPublico(documento("4", datos));
        assertEquals(Arrays.asList("https://a/1.webp", "https://a/2.webp", "https://a/3.webp"), modelo.getImagenes());
    }

    @Test(expected = CatalogoDocumentoMapper.DocumentoInvalidoException.class)
    public void imagenesConElementoNoStringEsInvalido() throws Exception {
        Map<String, Object> datos = datosPublicos(true);
        datos.put("imagenes", Arrays.asList("https://a/1.webp", 7L));
        CatalogoDocumentoMapper.mapearPublico(documento("4", datos));
    }

    @Test public void reconoceActivoEInactivoSinDefaults() throws Exception {
        assertTrue(CatalogoDocumentoMapper.mapearMaestro(maestro("1", true)).isActivo());
        assertFalse(CatalogoDocumentoMapper.mapearMaestro(maestro("1", false)).isActivo());
        assertTrue(CatalogoDocumentoMapper.mapearPublico(publico("1", true)).isActivo());
        assertFalse(CatalogoDocumentoMapper.mapearPublico(publico("1", false)).isActivo());
    }

    @Test public void conservaOrdenDecimalYAdmiteNumeroEntero() throws Exception {
        Map<String, Object> datos = datosPublicos(true);
        assertEquals(2.75, CatalogoDocumentoMapper.mapearPublico(documento("1", datos)).getOrden(), 0.0);
        datos.put("orden", 7L);
        assertEquals(7.0, CatalogoDocumentoMapper.mapearPublico(documento("1", datos)).getOrden(), 0.0);
    }

    @Test public void cadaCampoPublicoAusenteSeInforma() {
        for (String campo : datosPublicos(true).keySet()) {
            Map<String, Object> datos = datosPublicos(true); datos.remove(campo);
            DocumentoInvalidoException error = assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearPublico(documento("01", datos)));
            assertEquals("01", error.getId());
            assertTrue(error.getMessage(), error.getMessage().contains(campo));
        }
    }

    @Test public void cadaTipoPublicoIncompatibleSeRechaza() {
        Map<String, Object> incompatibles = new HashMap<>();
        incompatibles.put("nombre", false); incompatibles.put("busqueda", 5);
        incompatibles.put("categoria", Collections.emptyList()); incompatibles.put("marca", null);
        incompatibles.put("conectores", "USB-C"); incompatibles.put("imagen", 123L);
        incompatibles.put("disponibilidad", false); incompatibles.put("destacado", "true");
        incompatibles.put("activo", 1); incompatibles.put("orden", "2.75");
        incompatibles.put("actualizado", new Date());
        for (Map.Entry<String, Object> entrada : incompatibles.entrySet()) {
            Map<String, Object> datos = datosPublicos(true); datos.put(entrada.getKey(), entrada.getValue());
            DocumentoInvalidoException error = assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
            assertTrue(error.getMessage(), error.getMessage().contains(entrada.getKey()));
        }
    }

    @Test public void nullEnCualquierCampoPublicoNoSeSustituye() {
        for (String campo : datosPublicos(true).keySet()) {
            Map<String, Object> datos = datosPublicos(true); datos.put(campo, null);
            assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
        }
    }

    @Test public void maestroIncompletoOMalTipadoSeRechaza() {
        for (String campo : Arrays.asList("nombre", "activo")) {
            Map<String, Object> datos = new HashMap<>(); datos.put("nombre", "Ejemplo"); datos.put("activo", true);
            datos.remove(campo);
            assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearMaestro(documento("1", datos)));
            datos.put(campo, 123);
            assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearMaestro(documento("1", datos)));
        }
    }

    @Test public void listaDeConectoresRechazaNullTiposYTextoVacio() {
        for (List<?> conectores : Arrays.asList(Arrays.asList("USB-C", null), Arrays.asList(123), Arrays.asList("\u00a0"))) {
            Map<String, Object> datos = datosPublicos(true); datos.put("conectores", conectores);
            assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
        }
    }

    @Test public void rechazaDisponibilidadAjenaAlContrato() {
        Map<String, Object> datos = datosPublicos(true); datos.put("disponibilidad", "pendiente");
        assertThrows(DocumentoInvalidoException.class,
                () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
    }

    @Test public void rechazaOrdenNoFinitoSinCoercion() {
        for (double orden : new double[]{Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY}) {
            Map<String, Object> datos = datosPublicos(true); datos.put("orden", orden);
            assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
        }
    }

    @Test public void timestampPersistidoDebeExistirYSeConserva() throws Exception {
        Map<String, Object> datos = datosPublicos(true);
        Timestamp fecha = new Timestamp(50L, 10); datos.put("actualizado", fecha);
        assertSame(fecha, CatalogoDocumentoMapper.mapearPublico(documento("4", datos)).getActualizado());
        datos.put("actualizado", null);
        assertThrows(DocumentoInvalidoException.class,
                () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
    }

    @Test public void rechazaCamposPublicosExtrasSinExponerValores() {
        Map<String, Object> datos = datosPublicos(true); datos.put("precio_compra", "valor-confidencial");
        DocumentoInvalidoException error = assertThrows(DocumentoInvalidoException.class,
                () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
        assertFalse(error.getMessage().contains("valor-confidencial"));
        Map<String, Object> conId = datosPublicos(true); conId.put("id", "4");
        assertThrows(DocumentoInvalidoException.class,
                () -> CatalogoDocumentoMapper.mapearPublico(documento("4", conId)));
    }

    @Test public void conservaIdYTextosLiteralmente() throws Exception {
        Map<String, Object> datos = datosPublicos(true); datos.put("nombre", "  Nombre con espacios  ");
        ProductoPublico modelo = CatalogoDocumentoMapper.mapearPublico(documento(" 01 ", datos));
        assertEquals(" 01 ", modelo.getId()); assertEquals("  Nombre con espacios  ", modelo.getNombre());
    }

    @Test public void rechazaDocumentoOIdentidadAusentes() {
        assertThrows(DocumentoInvalidoException.class, () -> CatalogoDocumentoMapper.mapearPublico(null));
        for (String id : Arrays.asList(null, "")) {
            assertThrows(DocumentoInvalidoException.class, () -> CatalogoDocumentoMapper.mapearMaestro(maestro(id, true)));
        }
    }

    @Test public void validacionDeTextoNoSeOmiteEnLectura() {
        for (String campo : Arrays.asList("nombre", "categoria")) {
            Map<String, Object> datos = datosPublicos(true); datos.put(campo, " \t\u00a0");
            assertThrows(DocumentoInvalidoException.class,
                    () -> CatalogoDocumentoMapper.mapearPublico(documento("4", datos)));
        }
    }

    @Test public void listaPublicaEsUnaCopiaIndependiente() throws Exception {
        List<String> conectores = new ArrayList<>(Arrays.asList("USB-C"));
        Map<String, Object> datos = datosPublicos(true); datos.put("conectores", conectores);
        ProductoPublico modelo = CatalogoDocumentoMapper.mapearPublico(documento("4", datos));
        conectores.clear();
        assertEquals(Arrays.asList("USB-C"), modelo.getConectores());
    }
}
