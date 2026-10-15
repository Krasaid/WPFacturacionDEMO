package com.nexbytes.wpfacturaciondemo.catalogo;

import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Coleccion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Snapshot;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Suscripcion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.EstadoLectura;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.Resultado;

import org.junit.Before;
import org.junit.Test;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPruebasDatos.*;
import static org.junit.Assert.*;

public class CatalogoPublicoRepositoryTest {
    private final Fuente fuente = new Fuente();
    private final CatalogoPublicoRepository repositorio = new CatalogoPublicoRepository(fuente);
    private final List<Resultado> eventos = new ArrayList<>();
    private Suscripcion suscripcion;

    @Before public void observar() { suscripcion = repositorio.observarCatalogo(eventos::add); }

    @Test public void constructorNoRegistraLecturas() {
        Fuente aislada = new Fuente();
        new CatalogoPublicoRepository(aislada);
        assertTrue(aislada.registros.isEmpty());
    }

    @Test public void emiteCargaYAbreExactamenteLasDosColecciones() {
        assertEquals(1, eventos.size());
        assertEquals(EstadoLectura.CARGANDO, ultima().getEstado());
        assertEquals(EstadoLectura.CARGANDO, ultima().getInventario().getEstado());
        assertEquals(EstadoLectura.CARGANDO, ultima().getPublicaciones().getEstado());
        assertEquals(2, fuente.registros.size());
        assertEquals(Coleccion.INVENTARIO_MAESTRO, fuente.registros.get(0).coleccion);
        assertEquals(Coleccion.CATALOGO_PUBLICO, fuente.registros.get(1).coleccion);
    }

    @Test public void escrituraPendienteConTimestampEstimadoNoEsDocumentoInvalido() {
        // Con ServerTimestampBehavior.ESTIMATE un serverTimestamp pendiente llega como Timestamp, no como null.
        fuente.datos(Coleccion.INVENTARIO_MAESTRO, false, false, true, maestro("01", true));
        fuente.datos(Coleccion.CATALOGO_PUBLICO, false, true, true, publico("01", true));
        assertEquals(EstadoLectura.NO_CONFIRMADO, ultima().getEstado());
        assertTrue(ultima().getPublicaciones().getDocumentosInvalidos().isEmpty());
        assertTrue(ultima().getPublicaciones().hasEscriturasPendientes());
        assertEquals("01", fila("01").getPublico().getId());
        assertNotNull(fila("01").getPublico().getActualizado());
    }

    @Test public void escrituraPendienteSinTimestampSiSeriaInvalida() {
        // Documenta el sintoma que evita ESTIMATE: sin estimacion `actualizado` llega null.
        Map<String, Object> datos = datosPublicos(true);
        datos.put("actualizado", null);
        fuente.datos(Coleccion.INVENTARIO_MAESTRO, false, false, true, maestro("01", true));
        fuente.datos(Coleccion.CATALOGO_PUBLICO, false, true, true, documento("01", datos));
        assertEquals(EstadoLectura.DOCUMENTO_INVALIDO, ultima().getEstado());
        assertEquals(1, ultima().getPublicaciones().getDocumentosInvalidos().size());
    }

    @Test public void cruzaPorIdExactoYConservaActivosEInactivos() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true), maestro("1", false));
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("1", false));
        assertEquals(EstadoLectura.CONFIRMADO_SERVIDOR, ultima().getEstado());
        assertEquals(2, ultima().getInventario().getDocumentos().size());
        assertTrue(fila("01").getMaestro().isActivo()); assertFalse(fila("1").getMaestro().isActivo());
        assertEquals("01", fila("01").getMaestro().getId()); assertNull(fila("01").getPublico());
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, fila("01").getEstado());
        assertEquals("1", fila("1").getPublico().getId());
        assertEquals(FilaCatalogo.Estado.PREPARADO, fila("1").getEstado());
    }

    @Test public void recibePreparadosYPublicadosIncluidoAgotado() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("1", true), maestro("4", true));
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("1", false), publico("4", true));
        assertEquals(2, ultima().getPublicaciones().getDocumentos().size());
        assertEquals(FilaCatalogo.Estado.PREPARADO, fila("1").getEstado());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, fila("4").getEstado());
        assertEquals("agotado", fila("4").getPublico().getDisponibilidad());
    }

    @Test public void consultaAunPendienteNoSignificaSinPreparar() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        assertEquals(EstadoLectura.CARGANDO, ultima().getEstado());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("01").getEstado());
    }

    @Test public void errorPublicoNoEsColeccionVaciaConfirmada() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        Exception error = new IllegalStateException("permission-denied local");
        fuente.error(Coleccion.CATALOGO_PUBLICO, error);
        assertEquals(EstadoLectura.ERROR_CONSULTA, ultima().getEstado());
        assertSame(error, ultima().getPublicaciones().getError());
        assertFalse(ultima().getPublicaciones().isConfirmada());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("01").getEstado());
    }

    @Test public void errorInventarioNoSePresentaComoInventarioVacioConfirmado() {
        fuente.error(Coleccion.INVENTARIO_MAESTRO, new IllegalStateException("Fallo local"));
        fuente.servidor(Coleccion.CATALOGO_PUBLICO);
        assertTrue(ultima().getFilas().isEmpty());
        assertEquals(EstadoLectura.ERROR_CONSULTA, ultima().getInventario().getEstado());
        assertFalse(ultima().getInventario().isConfirmada());
        assertEquals(EstadoLectura.ERROR_CONSULTA, ultima().getEstado());
    }

    @Test public void cacheVaciaNoVerificaAusencia() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        fuente.datos(Coleccion.CATALOGO_PUBLICO, true, false, true);
        assertEquals(EstadoLectura.CACHE, ultima().getEstado());
        assertTrue(ultima().getPublicaciones().isDesdeCache());
        assertFalse(ultima().getPublicaciones().isConfirmada());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("01").getEstado());
    }

    @Test public void cambioSoloDeMetadatosServidorVerificaAusencia() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        fuente.datos(Coleccion.CATALOGO_PUBLICO, true, false, true);
        fuente.servidor(Coleccion.CATALOGO_PUBLICO);
        assertEquals(EstadoLectura.CONFIRMADO_SERVIDOR, ultima().getEstado());
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, fila("01").getEstado());
    }

    @Test public void publicacionEnCacheConservaDatosPeroNoEstadoConfirmado() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("4", true));
        fuente.datos(Coleccion.CATALOGO_PUBLICO, true, false, true, publico("4", true));
        assertNotNull(fila("4").getPublico());
        assertTrue(fila("4").getPublico().isActivo());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("4").getEstado());
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("4", true));
        assertEquals(FilaCatalogo.Estado.PUBLICADO, fila("4").getEstado());
    }

    @Test public void inventarioEnCacheTampocoConfirmaElCruce() {
        fuente.datos(Coleccion.INVENTARIO_MAESTRO, true, false, true, maestro("01", true));
        fuente.servidor(Coleccion.CATALOGO_PUBLICO);
        assertEquals(EstadoLectura.CACHE, ultima().getEstado());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("01").getEstado());
    }

    @Test public void escriturasPendientesNoConfirmanDatos() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        fuente.datos(Coleccion.CATALOGO_PUBLICO, false, true, true);
        assertEquals(EstadoLectura.NO_CONFIRMADO, ultima().getEstado());
        assertTrue(ultima().getPublicaciones().hasEscriturasPendientes());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("01").getEstado());
    }

    @Test public void lecturaIncompletaNoConfirmaAusencia() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        fuente.datos(Coleccion.CATALOGO_PUBLICO, false, false, false);
        assertEquals(EstadoLectura.NO_CONFIRMADO, ultima().getEstado());
        assertFalse(ultima().getPublicaciones().isCompleta());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("01").getEstado());
    }

    @Test public void documentoPublicoInvalidoNoSeInterpretaComoAusente() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        Map<String, Object> datos = datosPublicos(true); datos.remove("nombre");
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, documento("01", datos));
        assertEquals(EstadoLectura.DOCUMENTO_INVALIDO, ultima().getEstado());
        assertEquals("01", ultima().getPublicaciones().getDocumentosInvalidos().get(0).getId());
        assertEquals(Coleccion.CATALOGO_PUBLICO,
                ultima().getPublicaciones().getDocumentosInvalidos().get(0).getColeccion());
        assertEquals(FilaCatalogo.Estado.CON_ERROR, fila("01").getEstado());
        assertNull(fila("01").getPublico());
        assertFalse(fila("01").getErrores().isEmpty());
        assertTrue(ultima().getPublicaciones().getDocumentos().isEmpty());
    }

    @Test public void invalidoEnCacheConservaOrigenYErrorDeDocumento() {
        Map<String, Object> datos = datosPublicos(true); datos.put("activo", "false");
        fuente.datos(Coleccion.CATALOGO_PUBLICO, true, false, true, documento("4", datos));
        assertEquals(EstadoLectura.DOCUMENTO_INVALIDO, ultima().getPublicaciones().getEstado());
        assertTrue(ultima().getPublicaciones().isDesdeCache());
        assertFalse(ultima().getPublicaciones().isConfirmada());
    }

    @Test public void modelosValidosSiguenDisponiblesCuandoOtroDocumentoEsInvalido() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("1", true), maestro("4", true));
        Map<String, Object> datos = datosPublicos(true); datos.put("orden", "invalido");
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("1", false), documento("4", datos));
        assertEquals(1, ultima().getPublicaciones().getDocumentos().size());
        assertNotNull(fila("1").getPublico());
        assertEquals(FilaCatalogo.Estado.PREPARADO, fila("1").getEstado());
        assertEquals(FilaCatalogo.Estado.CON_ERROR, fila("4").getEstado());
    }

    @Test public void unInvalidoEntreVariosValidosNoVaciaNiDesverificaLaLista() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("1", true), maestro("2", true),
                maestro("3", true), maestro("4", true));
        Map<String, Object> malo = datosPublicos(true); malo.put("orden", "texto");
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("1", true), publico("2", false), documento("4", malo));
        assertTrue(ultima().getInventario().isConfirmada());
        assertTrue(ultima().getPublicaciones().isConfirmada());
        assertTrue(ultima().isVerificado());
        assertEquals(1, ultima().getTotalDocumentosInvalidos());
        assertEquals(4, ultima().getFilas().size());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, fila("1").getEstado());
        assertEquals(FilaCatalogo.Estado.PREPARADO, fila("2").getEstado());
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, fila("3").getEstado());
        assertEquals(FilaCatalogo.Estado.CON_ERROR, fila("4").getEstado());
        assertTrue(fila("4").getErrores().get(0).startsWith("orden"));
    }

    @Test public void invalidoEnCacheSigueSinVerificar() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("4", true));
        Map<String, Object> malo = datosPublicos(true); malo.put("orden", "texto");
        fuente.datos(Coleccion.CATALOGO_PUBLICO, true, false, true, documento("4", malo));
        assertFalse(ultima().isVerificado());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("4").getEstado());
    }

    @Test public void publicacionInvalidaSinMaestroSigueReportandose() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("1", true));
        Map<String, Object> malo = datosPublicos(true); malo.remove("nombre");
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, documento("9", malo));
        assertTrue(ultima().isVerificado());
        assertEquals(1, ultima().getFilas().size());
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, fila("1").getEstado());
        assertEquals(1, ultima().getTotalDocumentosInvalidos());
        assertEquals("9", ultima().getPublicaciones().getDocumentosInvalidos().get(0).getId());
    }

    @Test public void maestroInvalidoNoSeInventaParaUnaPublicacion() {
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("4", true));
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, documento("4", Collections.emptyMap()));
        assertEquals(EstadoLectura.DOCUMENTO_INVALIDO, ultima().getInventario().getEstado());
        assertTrue(ultima().getFilas().isEmpty());
        assertFalse(ultima().getPublicacionesSinMaestro().get(0).isConfirmada());
    }

    @Test public void publicacionSinMaestroSeInformaSinEliminarNiInventar() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO);
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("4", false));
        assertTrue(ultima().getFilas().isEmpty());
        assertEquals(1, ultima().getPublicacionesSinMaestro().size());
        assertEquals("4", ultima().getPublicacionesSinMaestro().get(0).getPublicacion().getId());
        assertTrue(ultima().getPublicacionesSinMaestro().get(0).isConfirmada());
        assertTrue(ultima().getPublicaciones().getDocumentos().containsKey("4"));
        assertEquals(2, fuente.registros.size());
    }

    @Test public void posibleHuerfanaNoSeConfirmaConInventarioEnCache() {
        fuente.datos(Coleccion.INVENTARIO_MAESTRO, true, false, true);
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("4", true));
        assertFalse(ultima().getPublicacionesSinMaestro().get(0).isConfirmada());
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("4", true));
        assertTrue(ultima().getPublicacionesSinMaestro().isEmpty());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, fila("4").getEstado());
    }

    @Test public void errorPosteriorConservaDatosPreviosComoNoVerificablesYSeRecupera() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("4", true));
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("4", true));
        Exception error = new IllegalStateException("Fallo posterior local");
        fuente.error(Coleccion.CATALOGO_PUBLICO, error);
        assertSame(error, ultima().getPublicaciones().getError());
        assertNotNull(fila("4").getPublico());
        assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila("4").getEstado());
        fuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("4", true));
        assertNull(ultima().getPublicaciones().getError());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, fila("4").getEstado());
    }

    @Test public void snapshotNullEsErrorYNoUnaColeccionVacia() {
        fuente.registros.get(1).observador.onDatos(null);
        assertEquals(EstadoLectura.ERROR_CONSULTA, ultima().getPublicaciones().getEstado());
        assertNotNull(ultima().getPublicaciones().getError());
    }

    @Test public void cancelarRetiraAmbosListenersUnaSolaVezYDescartaEventosTardios() {
        suscripcion.cancelar(); suscripcion.cancelar();
        assertEquals(1, fuente.registros.get(0).cancelaciones);
        assertEquals(1, fuente.registros.get(1).cancelaciones);
        int antes = eventos.size();
        fuente.registros.get(0).observador.onDatos(new Snapshot(Arrays.asList(maestro("1", true)), false, false, true));
        fuente.registros.get(1).observador.onError(new IllegalStateException("Evento tardio"));
        assertEquals(antes, eventos.size());
    }

    @Test public void cancelarDentroDelCallbackEsSeguro() {
        Fuente otraFuente = new Fuente();
        AtomicReference<Suscripcion> handle = new AtomicReference<>();
        List<Resultado> recibidos = new ArrayList<>();
        handle.set(new CatalogoPublicoRepository(otraFuente).observarCatalogo(resultado -> {
            recibidos.add(resultado);
            if (handle.get() != null) handle.get().cancelar();
        }));
        otraFuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("1", true));
        otraFuente.servidor(Coleccion.CATALOGO_PUBLICO, publico("1", true));
        assertEquals(2, recibidos.size());
        assertEquals(1, otraFuente.registros.get(0).cancelaciones);
        assertEquals(1, otraFuente.registros.get(1).cancelaciones);
    }

    @Test public void observacionesIndependientesNoSeCancelanEntreSi() {
        List<Resultado> otrosEventos = new ArrayList<>();
        Suscripcion otra = repositorio.observarCatalogo(otrosEventos::add);
        suscripcion.cancelar();
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("1", true));
        fuente.servidor(Coleccion.CATALOGO_PUBLICO);
        assertEquals(1, eventos.size());
        assertEquals(EstadoLectura.CONFIRMADO_SERVIDOR, otrosEventos.get(otrosEventos.size() - 1).getEstado());
        otra.cancelar();
    }

    @Test public void falloAlRegistrarSeComunicaComoError() {
        Fuente aislada = new Fuente(); aislada.falloAlRegistrar = Coleccion.CATALOGO_PUBLICO;
        List<Resultado> recibidos = new ArrayList<>();
        Suscripcion handle = new CatalogoPublicoRepository(aislada).observarCatalogo(recibidos::add);
        Resultado resultado = recibidos.get(recibidos.size() - 1);
        assertEquals(EstadoLectura.ERROR_CONSULTA, resultado.getEstado());
        assertNotNull(resultado.getPublicaciones().getError());
        handle.cancelar(); assertEquals(1, aislada.registros.get(0).cancelaciones);
    }

    @Test public void falloDeCancelacionNoDejaElOtroListenerActivo() {
        fuente.registros.get(0).falloAlCancelar = true;
        assertThrows(IllegalStateException.class, () -> suscripcion.cancelar());
        assertEquals(1, fuente.registros.get(0).cancelaciones);
        assertEquals(1, fuente.registros.get(1).cancelaciones);
        suscripcion.cancelar();
    }

    @Test public void idsDuplicadosSeRechazanSinSobrescribirModelos() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true), maestro("01", false));
        assertEquals(EstadoLectura.DOCUMENTO_INVALIDO, ultima().getInventario().getEstado());
        assertFalse(ultima().getInventario().getDocumentos().containsKey("01"));
        assertEquals("01", ultima().getInventario().getDocumentosInvalidos().get(0).getId());
    }

    @Test public void coleccionesVaciasSoloSonConfirmadasTrasDosLecturasServidor() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO);
        assertEquals(EstadoLectura.CARGANDO, ultima().getEstado());
        fuente.servidor(Coleccion.CATALOGO_PUBLICO);
        assertEquals(EstadoLectura.CONFIRMADO_SERVIDOR, ultima().getEstado());
        assertTrue(ultima().getFilas().isEmpty());
    }

    @Test public void resultadosNoPuedenSerModificadosPorElConsumidor() {
        fuente.servidor(Coleccion.INVENTARIO_MAESTRO, maestro("01", true));
        fuente.servidor(Coleccion.CATALOGO_PUBLICO);
        assertThrows(UnsupportedOperationException.class, () -> ultima().getFilas().clear());
        assertThrows(UnsupportedOperationException.class, () -> ultima().getInventario().getDocumentos().clear());
    }

    @Test public void contratoYRepositorioNoExponenOperacionesDeEscritura() {
        assertEquals(new HashSet<>(Arrays.asList("observarCatalogo")), metodosPublicos(CatalogoPublicoRepository.class));
        assertEquals(new HashSet<>(Arrays.asList("observar")), metodosPublicos(CatalogoFuenteLectura.class));
        assertEquals(new HashSet<>(Arrays.asList("observar")), metodosPublicos(CatalogoFuenteFirestore.class));
    }

    private Resultado ultima() { return eventos.get(eventos.size() - 1); }
    private FilaCatalogo fila(String id) {
        return ultima().getFilas().stream().filter(f -> id.equals(f.getMaestro().getId())).findFirst().get();
    }
    private static Set<String> metodosPublicos(Class<?> tipo) {
        Set<String> nombres = new HashSet<>();
        for (Method metodo : tipo.getDeclaredMethods()) {
            if (Modifier.isPublic(metodo.getModifiers())) nombres.add(metodo.getName());
        }
        return nombres;
    }
}
