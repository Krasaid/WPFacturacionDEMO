package com.nexbytes.wpfacturaciondemo.catalogo;

import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Suscripcion;

import java.util.Objects;

/** Lectura puntual inyectable de un producto; comparte mapper y modelos del catalogo. */
public final class CatalogoFormularioLectura {
    public enum Estado { CARGANDO, LISTO, ERROR, NO_VERIFICABLE, MAESTRO_INEXISTENTE }
    public interface Fuente {
        Suscripcion leer(String id, Respuesta respuesta);
    }
    public interface Respuesta {
        void onDatos(Documento maestro, Documento publico, boolean confirmados);
        void onError(Exception error);
    }
    public interface Observador { void onCambio(Estado estado, CatalogoFormularioBorrador borrador, Exception error); }
    private final String id;
    private final Fuente fuente;
    private Suscripcion suscripcion;
    private boolean activa;
    private long generacion;
    private Observador observador;

    public static boolean idValido(String id) { return id != null && !id.isEmpty() && !id.contains("/"); }
    public CatalogoFormularioLectura(String id, Fuente fuente) {
        if (!idValido(id)) throw new IllegalArgumentException("ID original invalido");
        this.id = id;
        this.fuente = Objects.requireNonNull(fuente);
    }
    public void iniciar(Observador nuevo) {
        if (activa) return;
        activa = true;
        observador = Objects.requireNonNull(nuevo);
        long turno = ++generacion;
        notificar(Estado.CARGANDO, null, null);
        if (!activa || turno != generacion) return;
        try {
            Suscripcion registro = Objects.requireNonNull(fuente.leer(id, new Respuesta() {
                @Override public void onDatos(Documento maestro, Documento publico, boolean confirmados) {
                    if (!activa || turno != generacion) return;
                    if (!confirmados) { notificar(Estado.NO_VERIFICABLE, null, null); return; }
                    if (maestro == null) { notificar(Estado.MAESTRO_INEXISTENTE, null, null); return; }
                    try {
                        if (!id.equals(maestro.getId()) || (publico != null && !id.equals(publico.getId()))) {
                            throw new IllegalArgumentException("La identidad recibida no coincide con el ID original");
                        }
                        ProductoMaestroCatalogo modeloMaestro = CatalogoDocumentoMapper.mapearMaestro(maestro);
                        // Un documento publico invalido se trata como ausente: publicar desde la app lo reescribe.
                        ProductoPublico modeloPublico = null;
                        if (publico != null) {
                            try { modeloPublico = CatalogoDocumentoMapper.mapearPublico(publico); }
                            catch (CatalogoDocumentoMapper.DocumentoInvalidoException invalido) { modeloPublico = null; }
                        }
                        notificar(Estado.LISTO, CatalogoFormularioBorrador.desde(
                                new FilaCatalogo(modeloMaestro, modeloPublico, true)), null);
                    } catch (Exception e) { onError(e); }
                }
                @Override public void onError(Exception error) {
                    if (activa && turno == generacion) notificar(Estado.ERROR, null,
                            error == null ? new IllegalStateException("Lectura sin causa de error") : error);
                }
            }));
            if (activa && turno == generacion) suscripcion = registro;
            else registro.cancelar();
        } catch (RuntimeException e) { if (activa && turno == generacion) notificar(Estado.ERROR, null, e); }
    }
    private void notificar(Estado estado, CatalogoFormularioBorrador borrador, Exception error) {
        if (observador != null) observador.onCambio(estado, borrador, error);
    }
    public void detener() {
        activa = false;
        ++generacion;
        observador = null;
        Suscripcion anterior = suscripcion;
        suscripcion = null;
        if (anterior != null) anterior.cancelar();
    }
}
