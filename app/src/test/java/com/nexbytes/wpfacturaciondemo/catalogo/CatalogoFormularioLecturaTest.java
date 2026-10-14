package com.nexbytes.wpfacturaciondemo.catalogo;

import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFormularioLectura.Estado;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFormularioLectura.Respuesta;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Suscripcion;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import static org.junit.Assert.*;

public class CatalogoFormularioLecturaTest {
    private final Fuente fuente = new Fuente();
    private final List<Estado> estados = new ArrayList<>();
    private CatalogoFormularioBorrador borrador;
    private Exception error;
    private CatalogoFormularioLectura crear(String id) {
        CatalogoFormularioLectura lectura = new CatalogoFormularioLectura(id, fuente);
        lectura.iniciar((e, b, causa) -> { estados.add(e); borrador = b; error = causa; });
        return lectura;
    }
    private Estado estado() { return estados.get(estados.size() - 1); }

    @Test public void constructorNoConsultaYIdSePasaLiteral() {
        new CatalogoFormularioLectura("01", fuente);
        assertTrue(fuente.ids.isEmpty());
        crear("01");
        assertEquals("01", fuente.ids.get(0));
        assertEquals(Estado.CARGANDO, estado());
    }
    @Test public void navegacionYLecturaDiferencian01Y1SinNormalizarlos() {
        CatalogoFormularioLectura a = crear("01");
        a.detener();
        crear("1");
        assertEquals(java.util.Arrays.asList("01", "1"), fuente.ids);
        assertTrue(CatalogoFormularioLectura.idValido(" 01 "));
    }
    @Test public void idAusenteOVacioORutaDeSubcoleccionSeRechaza() {
        for (String id : new String[]{null, "", "a/b"}) {
            assertThrows(IllegalArgumentException.class, () -> new CatalogoFormularioLectura(id, fuente));
        }
        assertTrue(fuente.ids.isEmpty());
    }
    @Test public void ausenciaPublicaConfirmadaPrecargaMaestroComoSinPreparar() {
        crear("01");
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("01", true), null, true);
        assertEquals(Estado.LISTO, estado());
        assertEquals("Maestro 01", borrador.getTexto("nombre"));
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, borrador.getEstadoEditorial());
    }
    @Test public void cargaPublicaExistentePrevaleceSobreMaestro() {
        crear("01");
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("01", true), CatalogoPruebasDatos.publico("01", false), true);
        assertEquals(Estado.LISTO, estado());
        assertEquals("Producto de prueba", borrador.getTexto("nombre"));
        assertEquals(FilaCatalogo.Estado.PREPARADO, borrador.getEstadoEditorial());
        assertFalse(borrador.isActivo());
    }
    @Test public void agotadoPublicadoNoCambiaActivoNiSuEstadoEditorial() {
        crear("01");
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("01", true), CatalogoPruebasDatos.publico("01", true), true);
        assertEquals("agotado", borrador.getTexto("disponibilidad"));
        assertEquals(FilaCatalogo.Estado.PUBLICADO, borrador.getEstadoEditorial());
    }
    @Test public void errorNuncaSeInterpretaComoAusencia() {
        crear("01");
        Exception causa = new IllegalStateException("Lectura fallida");
        fuente.ultima().onError(causa);
        assertEquals(Estado.ERROR, estado());
        assertSame(causa, error);
        assertNull(borrador);
    }
    @Test public void informacionNoConfirmadaNoPermitePreparar() {
        crear("01");
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("01", true), null, false);
        assertEquals(Estado.NO_VERIFICABLE, estado());
        assertNull(borrador);
    }
    @Test public void ausenciaDeAmbosDocumentosEnCacheNoEsMaestroInexistenteConfirmado() {
        crear("01");
        fuente.ultima().onDatos(null, null, false);
        assertEquals(Estado.NO_VERIFICABLE, estado());
    }
    @Test public void publicacionHuerfanaNoInventaUnMaestro() {
        crear("01");
        fuente.ultima().onDatos(null, CatalogoPruebasDatos.publico("01", false), true);
        assertEquals(Estado.MAESTRO_INEXISTENTE, estado());
        assertNull(borrador);
    }
    @Test public void publicoInvalidoSeEditaComoSinPublicarParaPoderCorregirlo() {
        crear("01");
        Map<String, Object> datos = CatalogoPruebasDatos.datosPublicos(false);
        datos.remove("categoria");
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("01", true), CatalogoPruebasDatos.documento("01", datos), true);
        assertEquals(Estado.LISTO, estado());
        assertNotNull(borrador);
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, borrador.getEstadoEditorial());
        assertEquals("", borrador.getTexto("categoria"));
    }
    @Test public void maestroInvalidoSigueMostrandoError() {
        crear("01");
        fuente.ultima().onDatos(CatalogoPruebasDatos.documento("01", new java.util.HashMap<>()), null, true);
        assertEquals(Estado.ERROR, estado());
        assertTrue(error instanceof CatalogoDocumentoMapper.DocumentoInvalidoException);
        assertNull(borrador);
    }
    @Test public void idsRecibidosDiferentesSeRechazan() {
        crear("01");
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("1", true), null, true);
        assertEquals(Estado.ERROR, estado());
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("01", true), CatalogoPruebasDatos.publico("1", false), true);
        assertEquals(Estado.ERROR, estado());
        assertNull(borrador);
    }
    @Test public void iniciarDosVecesNoDuplicaLecturas() {
        CatalogoFormularioLectura lectura = crear("01");
        lectura.iniciar((e, b, causa) -> fail("No debe sustituir la observacion"));
        assertEquals(1, fuente.ids.size());
    }
    @Test public void cancelarDescartaCallbacksTardiosYLiberaUnaSolaVez() {
        CatalogoFormularioLectura lectura = crear("01");
        Respuesta anterior = fuente.ultima();
        int previos = estados.size();
        lectura.detener();
        lectura.detener();
        anterior.onError(new IllegalStateException());
        anterior.onDatos(CatalogoPruebasDatos.maestro("01", true), null, true);
        assertEquals(previos, estados.size());
        assertEquals(1, fuente.cancelaciones);
    }
    @Test public void reintentoVuelveALeerYNoRecibeCallbacksDeLaOperacionAnterior() {
        CatalogoFormularioLectura lectura = crear("01");
        Respuesta anterior = fuente.ultima();
        anterior.onError(new IllegalStateException());
        lectura.detener();
        lectura.iniciar((e, b, causa) -> { estados.add(e); borrador = b; });
        anterior.onDatos(CatalogoPruebasDatos.maestro("01", true), null, true);
        assertEquals(Estado.CARGANDO, estado());
        fuente.ultima().onDatos(CatalogoPruebasDatos.maestro("01", true), null, true);
        assertEquals(Estado.LISTO, estado());
        assertEquals(2, fuente.ids.size());
    }
    @Test public void cancelarDuranteCargaInicialImpideConsultar() {
        CatalogoFormularioLectura lectura = new CatalogoFormularioLectura("01", fuente);
        lectura.iniciar((e, b, causa) -> lectura.detener());
        assertTrue(fuente.ids.isEmpty());
    }
    @Test public void falloDeFuenteAlIniciarSeComunicaComoError() {
        CatalogoFormularioLectura lectura = new CatalogoFormularioLectura("01", (id, respuesta) -> {
            throw new IllegalStateException("Fallo al iniciar");
        });
        lectura.iniciar((e, b, causa) -> { estados.add(e); error = causa; });
        assertEquals(Estado.ERROR, estado());
        assertNotNull(error);
    }
    private static final class Fuente implements CatalogoFormularioLectura.Fuente {
        final List<String> ids = new ArrayList<>();
        final List<Respuesta> respuestas = new ArrayList<>();
        int cancelaciones;
        @Override public Suscripcion leer(String id, Respuesta respuesta) {
            ids.add(id); respuestas.add(respuesta);
            return () -> cancelaciones++;
        }
        Respuesta ultima() { return respuestas.get(respuestas.size() - 1); }
    }
}
