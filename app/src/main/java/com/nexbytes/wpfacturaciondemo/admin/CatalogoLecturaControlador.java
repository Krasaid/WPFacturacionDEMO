package com.nexbytes.wpfacturaciondemo.admin;

import com.nexbytes.wpfacturaciondemo.admin.CatalogoPublicoAdapter.FiltradoLocal;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Suscripcion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.EstadoLectura;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.Resultado;

import java.util.Collections;
import java.util.Objects;

/** Estado visual Java local. Usar desde el hilo de UI; no conserva vistas ni Context. */
public final class CatalogoLecturaControlador {
    public enum Vacio { NINGUNO, SIN_COINCIDENCIAS, SIN_DATOS_CONFIRMADOS, LECTURA_NO_VERIFICADA }
    public interface Observador { void onCambio(Vista vista); }

    public static final class Vista {
        private final Resultado resultado;
        private final FiltradoLocal.Resultado filtrado;
        private final Vacio vacio;
        Vista(Resultado resultado, String busqueda, FiltradoLocal.Filtro filtro) {
            this.resultado = resultado;
            this.filtrado = FiltradoLocal.aplicar(resultado == null ? Collections.emptyList()
                    : resultado.getFilas(), busqueda, filtro);
            vacio = !filtrado.sinResultados() ? Vacio.NINGUNO
                    : resultado == null || resultado.getEstado() != EstadoLectura.CONFIRMADO_SERVIDOR
                    ? Vacio.LECTURA_NO_VERIFICADA
                    : filtrado.getTotal() == 0 ? Vacio.SIN_DATOS_CONFIRMADOS : Vacio.SIN_COINCIDENCIAS;
        }
        public Resultado getResultado() { return resultado; }
        public FiltradoLocal.Resultado getFiltrado() { return filtrado; }
        public Vacio getVacio() { return vacio; }
        public EstadoLectura getEstado() { return resultado == null ? EstadoLectura.CARGANDO : resultado.getEstado(); }
        public boolean permiteReintento() { return getEstado() == EstadoLectura.ERROR_CONSULTA; }
    }

    private final CatalogoPublicoRepository repositorio;
    private Suscripcion suscripcion;
    private Observador observador;
    private boolean observando;
    private long generacion;
    private Resultado resultado;
    private String busqueda = "";
    private FiltradoLocal.Filtro filtro = FiltradoLocal.Filtro.TODOS;

    public CatalogoLecturaControlador(CatalogoPublicoRepository repositorio) {
        this.repositorio = Objects.requireNonNull(repositorio);
    }

    public void iniciar(Observador nuevo) {
        if (observando) return;
        observando = true;
        observador = Objects.requireNonNull(nuevo);
        long turno = ++generacion;
        Suscripcion registro = repositorio.observarCatalogo(datos -> {
            if (!observando || turno != generacion) return;
            resultado = datos;
            notificar();
        });
        if (observando && turno == generacion) suscripcion = registro;
        else registro.cancelar();
    }

    public void detener() {
        observando = false;
        ++generacion;
        observador = null;
        resultado = null;
        Suscripcion anterior = suscripcion;
        suscripcion = null;
        if (anterior != null) anterior.cancelar();
    }

    public void reintentar(Observador nuevo) { detener(); iniciar(nuevo); }

    public void seleccionar(String texto, FiltradoLocal.Filtro seleccionado) {
        busqueda = texto == null ? "" : texto;
        filtro = Objects.requireNonNull(seleccionado);
        notificar();
    }
    public String getBusqueda() { return busqueda; }
    public FiltradoLocal.Filtro getFiltro() { return filtro; }
    public Vista getVista() { return new Vista(resultado, busqueda, filtro); }
    private void notificar() { if (observador != null) observador.onCambio(getVista()); }
}
