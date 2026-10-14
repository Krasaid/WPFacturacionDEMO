package com.nexbytes.wpfacturaciondemo.admin;

import com.nexbytes.wpfacturaciondemo.admin.CatalogoPublicoAdapter.FiltradoLocal.Filtro;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteSimulada;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteSimulada.Escenario;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.EstadoLectura;
import com.nexbytes.wpfacturaciondemo.catalogo.FilaCatalogo;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;

import static org.junit.Assert.*;

/** Pruebas JVM de la misma proyeccion visual utilizada por el Fragment. Sin vistas ni clientes Firebase. */
public class CatalogoLecturaControladorTest {
    private final CatalogoFuenteSimulada fuente = new CatalogoFuenteSimulada(true);
    private final CatalogoLecturaControlador controlador = new CatalogoLecturaControlador(new CatalogoPublicoRepository(fuente));
    private final List<CatalogoLecturaControlador.Vista> eventos = new ArrayList<>();

    private void iniciar(Escenario escenario) {
        controlador.iniciar(eventos::add);
        fuente.emitir(escenario);
    }

    @Test public void simularEstaProhibidoSinDepuracion() {
        assertThrows(IllegalStateException.class, () -> new CatalogoFuenteSimulada(false));
    }

    @Test public void construirNoRegistraNiEntregaDatos() {
        assertEquals(0, fuente.getListenersActivos());
        assertEquals(EstadoLectura.CARGANDO, controlador.getVista().getEstado());
        assertTrue(eventos.isEmpty());
    }

    @Test public void cargandoEsVisibleSinAusenciaVerificada() {
        iniciar(Escenario.CARGANDO);
        assertEquals(EstadoLectura.CARGANDO, actual().getEstado());
        assertEquals(CatalogoLecturaControlador.Vacio.LECTURA_NO_VERIFICADA, actual().getVacio());
        assertEquals(EstadoLectura.CARGANDO, actual().getResultado().getInventario().getEstado());
        assertEquals(EstadoLectura.CARGANDO, actual().getResultado().getPublicaciones().getEstado());
    }

    @Test public void cadaEscenarioProduceSuEstadoGeneral() {
        for (Escenario escenario : Escenario.values()) {
            controlador.detener();
            iniciar(escenario);
            assertEquals(EstadoLectura.valueOf(escenario.name()), actual().getEstado());
        }
    }

    @Test public void filasProcedenDelResultadoDelRepositorio() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        assertIds("01", "1", "4", "5");
        assertEquals(actual().getResultado().getFilas(), actual().getFiltrado().getFilas());
        assertEquals(4, actual().getFiltrado().getTotal());
        assertEquals(FilaCatalogo.Estado.SIN_PREPARAR, actual().getFiltrado().getFilas().get(0).getEstado());
        assertEquals(FilaCatalogo.Estado.PREPARADO, actual().getFiltrado().getFilas().get(1).getEstado());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, actual().getFiltrado().getFilas().get(2).getEstado());
    }

    @Test public void ids01Y1NoSeConfunden() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.seleccionar("01", Filtro.TODOS);
        assertIds("01");
        controlador.seleccionar("1", Filtro.TODOS);
        assertIds("1");
        controlador.seleccionar("0001", Filtro.TODOS);
        assertIds();
    }

    @Test public void nombresIgnoranAcentosYMayusculas() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.seleccionar("PORTATIL", Filtro.TODOS);
        assertIds("1");
        controlador.seleccionar("bateria", Filtro.TODOS);
        assertIds("5");
    }

    @Test public void preparadosYPublicadosEstanSeparados() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.seleccionar("", Filtro.PREPARADOS);
        assertIds("1");
        controlador.seleccionar("", Filtro.PUBLICADOS);
        assertIds("4", "5");
        assertEquals(2, actual().getFiltrado().getVisibles());
        assertEquals(4, actual().getFiltrado().getTotal());
    }

    @Test public void agotadoContinuaPublicado() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.seleccionar("5", Filtro.PUBLICADOS);
        assertIds("5");
        FilaCatalogo fila = actual().getFiltrado().getFilas().get(0);
        assertEquals("agotado", fila.getPublico().getDisponibilidad());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, fila.getEstado());
    }

    @Test public void busquedaYFiltroSeCombinan() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.seleccionar("portatil", Filtro.PREPARADOS);
        assertIds("1");
        controlador.seleccionar("portatil", Filtro.PUBLICADOS);
        assertIds();
        assertEquals(CatalogoLecturaControlador.Vacio.SIN_COINCIDENCIAS, actual().getVacio());
    }

    @Test public void cacheEsProvisionalAunqueContengaPublicaciones() {
        iniciar(Escenario.CACHE);
        assertIds("01", "1", "4", "5");
        assertEquals(EstadoLectura.CACHE, actual().getResultado().getInventario().getEstado());
        assertTrue(actual().getResultado().getPublicaciones().isDesdeCache());
        assertTodasNoVerificables();
        controlador.seleccionar("", Filtro.SIN_PREPARAR);
        assertIds();
        assertEquals(CatalogoLecturaControlador.Vacio.LECTURA_NO_VERIFICADA, actual().getVacio());
    }

    @Test public void incompletoNoConfirmaAusencia() {
        iniciar(Escenario.NO_CONFIRMADO);
        assertFalse(actual().getResultado().getPublicaciones().isCompleta());
        assertTodasNoVerificables();
        controlador.seleccionar("01", Filtro.SIN_PREPARAR);
        assertIds();
        assertEquals(CatalogoLecturaControlador.Vacio.LECTURA_NO_VERIFICADA, actual().getVacio());
    }

    @Test public void errorEsVisibleConCausaYReintento() {
        iniciar(Escenario.ERROR_CONSULTA);
        assertEquals(EstadoLectura.ERROR_CONSULTA, actual().getEstado());
        assertNotNull(actual().getResultado().getPublicaciones().getError());
        assertTrue(actual().getResultado().getPublicaciones().getError().getMessage().contains("DEMO"));
        assertTrue(actual().permiteReintento());
        assertTodasNoVerificables();
    }

    @Test public void reintentoReiniciaLaLecturaYObtieneRespuestaSimuladaValida() {
        iniciar(Escenario.ERROR_CONSULTA);
        controlador.reintentar(eventos::add);
        assertEquals(EstadoLectura.CARGANDO, actual().getEstado());
        assertEquals(2, fuente.getListenersActivos());
        fuente.reintentar();
        assertEquals(EstadoLectura.CONFIRMADO_SERVIDOR, actual().getEstado());
        assertFalse(actual().permiteReintento());
        assertIds("01", "1", "4", "5");
    }

    @Test public void documentoInvalidoPresentaIncidenciaSinInventarDatos() {
        iniciar(Escenario.DOCUMENTO_INVALIDO);
        assertEquals(1, actual().getResultado().getPublicaciones().getDocumentosInvalidos().size());
        assertEquals("4", actual().getResultado().getPublicaciones().getDocumentosInvalidos().get(0).getId());
        assertNull(actual().getResultado().getPublicaciones().getDocumentos().get("4"));
        assertNull(actual().getResultado().getFilas().get(2).getPublico());
        assertEquals(FilaCatalogo.Estado.CON_ERROR, actual().getResultado().getFilas().get(2).getEstado());
        assertTrue(actual().getResultado().isVerificado());
        assertEquals(4, actual().getFiltrado().getTotal());
        controlador.seleccionar("", Filtro.PUBLICADOS);
        assertFalse(actual().getFiltrado().getFilas().stream().anyMatch(f -> "4".equals(f.getMaestro().getId())));
        controlador.seleccionar("", Filtro.SIN_PREPARAR);
        assertFalse(actual().getFiltrado().getFilas().stream().anyMatch(f -> "4".equals(f.getMaestro().getId())));
        controlador.seleccionar("", Filtro.TODOS);
        assertTrue(actual().getFiltrado().getFilas().stream().anyMatch(f -> "4".equals(f.getMaestro().getId())));
        assertFalse(actual().permiteReintento());
    }

    @Test public void huerfanoEsIncidenciaSeparadaYNoCuentaComoMaestro() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        assertEquals(1, actual().getResultado().getPublicacionesSinMaestro().size());
        assertEquals("HUERFANO-01", actual().getResultado().getPublicacionesSinMaestro().get(0).getPublicacion().getId());
        assertTrue(actual().getResultado().getPublicacionesSinMaestro().get(0).isConfirmada());
        assertEquals(4, actual().getFiltrado().getTotal());
        controlador.seleccionar("HUERFANO-01", Filtro.TODOS);
        assertIds();
        assertEquals(1, actual().getResultado().getPublicacionesSinMaestro().size());
    }

    @Test public void huerfanoEnCacheEsSoloProvisional() {
        iniciar(Escenario.CACHE);
        assertFalse(actual().getResultado().getPublicacionesSinMaestro().get(0).isConfirmada());
    }

    @Test public void filtrosSeConservanAlDetenerYReiniciar() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.seleccionar("bateria", Filtro.PUBLICADOS);
        controlador.detener();
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        assertEquals("bateria", controlador.getBusqueda());
        assertEquals(Filtro.PUBLICADOS, controlador.getFiltro());
        assertIds("5");
    }

    @Test public void nuevaInstanciaRestauraBusquedaYFiltroComoElFragment() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.seleccionar("01", Filtro.SIN_PREPARAR);
        CatalogoLecturaControlador recreado = new CatalogoLecturaControlador(new CatalogoPublicoRepository(fuente));
        recreado.seleccionar(controlador.getBusqueda(), controlador.getFiltro());
        controlador.detener();
        recreado.iniciar(v -> { });
        fuente.emitir(Escenario.CONFIRMADO_SERVIDOR);
        assertEquals("01", recreado.getBusqueda());
        assertEquals(Filtro.SIN_PREPARAR, recreado.getFiltro());
        assertEquals("01", recreado.getVista().getFiltrado().getFilas().get(0).getMaestro().getId());
        recreado.detener();
    }

    @Test public void iniciarDosVecesNoDuplicaListeners() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        controlador.iniciar(v -> fail("No debe reemplazar el observador vigente"));
        assertEquals(2, fuente.getListenersActivos());
    }

    @Test public void detenerLiberaAmbasLecturasYNoNotificaDespues() {
        iniciar(Escenario.CONFIRMADO_SERVIDOR);
        int previos = eventos.size();
        controlador.detener();
        controlador.detener();
        assertEquals(0, fuente.getListenersActivos());
        fuente.emitir(Escenario.CACHE);
        assertEquals(previos, eventos.size());
        assertNull(controlador.getVista().getResultado());
    }

    @Test public void callbacksTardiosNoAlteranLaNuevaObservacion() {
        FuenteTardia tardia = new FuenteTardia();
        CatalogoLecturaControlador aislado = new CatalogoLecturaControlador(new CatalogoPublicoRepository(tardia));
        List<CatalogoLecturaControlador.Vista> recibidos = new ArrayList<>();
        aislado.iniciar(recibidos::add);
        aislado.detener();
        aislado.iniciar(recibidos::add);
        int previos = recibidos.size();
        tardia.observadores.get(0).onError(new IllegalStateException("tardio"));
        tardia.observadores.get(1).onDatos(new CatalogoFuenteLectura.Snapshot(Collections.emptyList(), false, false, true));
        assertEquals(previos, recibidos.size());
        assertEquals(EstadoLectura.CARGANDO, aislado.getVista().getEstado());
        aislado.detener();
        assertEquals(4, tardia.cancelaciones);
    }

    @Test public void detenerDuranteCallbackInicialCancelaSuscripcionAlRetornar() {
        controlador.iniciar(v -> controlador.detener());
        assertEquals(0, fuente.getListenersActivos());
        assertNull(controlador.getVista().getResultado());
    }

    @Test public void vacioSoloSeDeclaraConfirmadoConAmbasLecturasCompletas() {
        FuenteTardia vacia = new FuenteTardia();
        CatalogoLecturaControlador aislado = new CatalogoLecturaControlador(new CatalogoPublicoRepository(vacia));
        aislado.iniciar(v -> { });
        vacia.observadores.get(0).onDatos(new CatalogoFuenteLectura.Snapshot(Collections.emptyList(), false, false, true));
        assertEquals(CatalogoLecturaControlador.Vacio.LECTURA_NO_VERIFICADA, aislado.getVista().getVacio());
        vacia.observadores.get(1).onError(new IllegalStateException("DEMO"));
        assertEquals(CatalogoLecturaControlador.Vacio.LECTURA_NO_VERIFICADA, aislado.getVista().getVacio());
        vacia.observadores.get(1).onDatos(new CatalogoFuenteLectura.Snapshot(Collections.emptyList(), false, false, true));
        assertEquals(CatalogoLecturaControlador.Vacio.SIN_DATOS_CONFIRMADOS, aislado.getVista().getVacio());
        aislado.detener();
    }

    private CatalogoLecturaControlador.Vista actual() { return eventos.get(eventos.size() - 1); }
    private void assertIds(String... ids) {
        assertEquals(Arrays.asList(ids), actual().getFiltrado().getFilas().stream()
                .map(f -> f.getMaestro().getId()).collect(Collectors.toList()));
    }
    private void assertTodasNoVerificables() {
        for (FilaCatalogo fila : actual().getResultado().getFilas()) {
            assertEquals(FilaCatalogo.Estado.NO_VERIFICABLE, fila.getEstado());
        }
    }
    private static final class FuenteTardia implements CatalogoFuenteLectura {
        final List<Observador> observadores = new ArrayList<>();
        int cancelaciones;
        @Override public Suscripcion observar(Coleccion coleccion, Observador observador) {
            observadores.add(observador);
            return () -> cancelaciones++;
        }
    }
}
