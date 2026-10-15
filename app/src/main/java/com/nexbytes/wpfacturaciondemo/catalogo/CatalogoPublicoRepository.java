package com.nexbytes.wpfacturaciondemo.catalogo;

import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoDocumentoMapper.DocumentoInvalidoException;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Coleccion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Observador;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Snapshot;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Suscripcion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Repositorio solo de lectura; el constructor no inicia consultas ni listeners. */
public final class CatalogoPublicoRepository {
    public enum EstadoLectura {
        CARGANDO, CONFIRMADO_SERVIDOR, CACHE, NO_CONFIRMADO, ERROR_CONSULTA, DOCUMENTO_INVALIDO
    }

    public interface Callback {
        /** Incluye carga, datos, origen, errores y publicaciones sin maestro. */
        void onCambio(Resultado resultado);
    }

    private final CatalogoFuenteLectura fuente;

    public CatalogoPublicoRepository(CatalogoFuenteLectura fuente) {
        this.fuente = Objects.requireNonNull(fuente);
    }

    /** Inicia dos lecturas completas. El llamador debe cancelar al dejar de observar. */
    public Suscripcion observarCatalogo(Callback callback) {
        Observacion observacion = new Observacion(Objects.requireNonNull(callback));
        observacion.emitir();
        observacion.registrar(Coleccion.INVENTARIO_MAESTRO);
        observacion.registrar(Coleccion.CATALOGO_PUBLICO);
        return observacion;
    }

    public static final class Lectura<T> {
        private final EstadoLectura estado;
        private final Map<String, T> documentos;
        private final List<DocumentoInvalidoException> documentosInvalidos;
        private final Exception error;
        private final boolean desdeCache, escriturasPendientes, completa;

        private Lectura(EstadoLectura estado, Map<String, T> documentos,
                        List<DocumentoInvalidoException> invalidos, Exception error,
                        boolean desdeCache, boolean escriturasPendientes, boolean completa) {
            this.estado = estado;
            this.documentos = Collections.unmodifiableMap(new LinkedHashMap<>(documentos));
            this.documentosInvalidos = Collections.unmodifiableList(new ArrayList<>(invalidos));
            this.error = error;
            this.desdeCache = desdeCache;
            this.escriturasPendientes = escriturasPendientes;
            this.completa = completa;
        }

        public EstadoLectura getEstado() { return estado; }
        public Map<String, T> getDocumentos() { return documentos; }
        public List<DocumentoInvalidoException> getDocumentosInvalidos() { return documentosInvalidos; }
        public Exception getError() { return error; }
        public boolean isDesdeCache() { return desdeCache; }
        public boolean hasEscriturasPendientes() { return escriturasPendientes; }
        public boolean isCompleta() { return completa; }
        /**
         * Servidor, completa y sin escrituras pendientes. Es independiente de que haya
         * documentos invalidos: esos se reportan aparte y no invalidan al resto.
         */
        public boolean isConfirmada() {
            return error == null && estado != EstadoLectura.CARGANDO && !desdeCache
                    && !escriturasPendientes && completa;
        }
    }

    /** Es una candidata mientras el cruce no este confirmado; nunca inventa un maestro. */
    public static final class PublicacionSinMaestro {
        private final ProductoPublico publicacion;
        private final boolean confirmada;
        private PublicacionSinMaestro(ProductoPublico publicacion, boolean confirmada) {
            this.publicacion = publicacion;
            this.confirmada = confirmada;
        }
        public ProductoPublico getPublicacion() { return publicacion; }
        public boolean isConfirmada() { return confirmada; }
    }

    public static final class Resultado {
        private final Lectura<ProductoMaestroCatalogo> inventario;
        private final Lectura<ProductoPublico> publicaciones;
        private final List<FilaCatalogo> filas;
        private final List<PublicacionSinMaestro> publicacionesSinMaestro;
        private final boolean verificado;

        private Resultado(Lectura<ProductoMaestroCatalogo> inventario, Lectura<ProductoPublico> publicaciones) {
            this.inventario = inventario;
            this.publicaciones = publicaciones;
            verificado = inventario.isConfirmada() && publicaciones.isConfirmada();
            Map<String, List<String>> erroresPublicos = new HashMap<>();
            for (DocumentoInvalidoException invalido : publicaciones.getDocumentosInvalidos()) {
                erroresPublicos.put(invalido.getId(), invalido.getErrores());
            }
            List<FilaCatalogo> cruce = new ArrayList<>();
            for (ProductoMaestroCatalogo maestro : inventario.getDocumentos().values()) {
                cruce.add(new FilaCatalogo(maestro, publicaciones.getDocumentos().get(maestro.getId()),
                        verificado, erroresPublicos.get(maestro.getId())));
            }
            Set<String> maestrosInvalidos = new HashSet<>();
            for (DocumentoInvalidoException invalido : inventario.getDocumentosInvalidos()) {
                maestrosInvalidos.add(invalido.getId());
            }
            List<PublicacionSinMaestro> sinMaestro = new ArrayList<>();
            for (ProductoPublico publico : publicaciones.getDocumentos().values()) {
                if (!inventario.getDocumentos().containsKey(publico.getId())) {
                    // Si su maestro existe pero es invalido, la ausencia no esta demostrada.
                    sinMaestro.add(new PublicacionSinMaestro(publico,
                            verificado && !maestrosInvalidos.contains(publico.getId())));
                }
            }
            filas = Collections.unmodifiableList(cruce);
            publicacionesSinMaestro = Collections.unmodifiableList(sinMaestro);
        }

        /** Ambas lecturas confirmadas por el servidor; los documentos invalidos no cuentan. */
        public boolean isVerificado() { return verificado; }
        public int getTotalDocumentosInvalidos() {
            return inventario.getDocumentosInvalidos().size() + publicaciones.getDocumentosInvalidos().size();
        }
        public Lectura<ProductoMaestroCatalogo> getInventario() { return inventario; }
        public Lectura<ProductoPublico> getPublicaciones() { return publicaciones; }
        public List<FilaCatalogo> getFilas() { return filas; }
        public List<PublicacionSinMaestro> getPublicacionesSinMaestro() { return publicacionesSinMaestro; }

        public EstadoLectura getEstado() {
            EstadoLectura[] prioridad = { EstadoLectura.ERROR_CONSULTA, EstadoLectura.DOCUMENTO_INVALIDO,
                    EstadoLectura.CARGANDO, EstadoLectura.CACHE, EstadoLectura.NO_CONFIRMADO };
            for (EstadoLectura estado : prioridad) {
                if (inventario.getEstado() == estado || publicaciones.getEstado() == estado) return estado;
            }
            return EstadoLectura.CONFIRMADO_SERVIDOR;
        }
    }

    private interface Mapeador<T> {
        T mapear(Documento documento) throws DocumentoInvalidoException;
    }

    private static <T> Lectura<T> convertir(Snapshot snapshot, Coleccion coleccion, Mapeador<T> mapeador) {
        Map<String, T> modelos = new LinkedHashMap<>();
        Set<String> idsVistos = new HashSet<>();
        List<DocumentoInvalidoException> invalidos = new ArrayList<>();
        for (Documento documento : snapshot.getDocumentos()) {
            try {
                T modelo = mapeador.mapear(documento);
                String id = documento.getId();
                if (!idsVistos.add(id)) {
                    modelos.remove(id);
                    throw new DocumentoInvalidoException(coleccion, id,
                            Collections.singletonList("id: duplicado en la lectura"));
                }
                modelos.put(id, modelo);
            } catch (DocumentoInvalidoException e) {
                invalidos.add(e);
            }
        }
        EstadoLectura estado = !invalidos.isEmpty() ? EstadoLectura.DOCUMENTO_INVALIDO
                : snapshot.isDesdeCache() ? EstadoLectura.CACHE
                : snapshot.hasEscriturasPendientes() || !snapshot.isCompleto() ? EstadoLectura.NO_CONFIRMADO
                : EstadoLectura.CONFIRMADO_SERVIDOR;
        return new Lectura<>(estado, modelos, invalidos, null, snapshot.isDesdeCache(),
                snapshot.hasEscriturasPendientes(), snapshot.isCompleto());
    }

    private static <T> Lectura<T> cargando() {
        return new Lectura<>(EstadoLectura.CARGANDO, Collections.emptyMap(), Collections.emptyList(),
                null, false, false, false);
    }

    private static <T> Lectura<T> conError(Lectura<T> previa, Exception error) {
        return new Lectura<>(EstadoLectura.ERROR_CONSULTA, previa.documentos, previa.documentosInvalidos,
                error, previa.desdeCache, previa.escriturasPendientes, previa.completa);
    }

    private final class Observacion implements Suscripcion {
        private Callback callback;
        private boolean cancelada;
        private final List<Suscripcion> registros = new ArrayList<>();
        private Lectura<ProductoMaestroCatalogo> inventario = cargando();
        private Lectura<ProductoPublico> publicaciones = cargando();

        Observacion(Callback callback) { this.callback = callback; }

        void registrar(Coleccion coleccion) {
            synchronized (this) { if (cancelada) return; }
            Suscripcion registro;
            try {
                registro = Objects.requireNonNull(fuente.observar(coleccion, new Observador() {
                    @Override public void onDatos(Snapshot snapshot) { recibir(coleccion, snapshot); }
                    @Override public void onError(Exception error) { fallar(coleccion, error); }
                }), "La fuente debe devolver una suscripcion");
            } catch (RuntimeException e) {
                fallar(coleccion, e);
                return;
            }
            boolean retirar;
            synchronized (this) {
                retirar = cancelada;
                if (!retirar) registros.add(registro);
            }
            if (retirar) registro.cancelar();
        }

        synchronized void recibir(Coleccion coleccion, Snapshot snapshot) {
            if (cancelada) return;
            if (snapshot == null) {
                fallar(coleccion, new IllegalStateException("La fuente entrego un snapshot null"));
                return;
            }
            try {
                if (coleccion == Coleccion.INVENTARIO_MAESTRO) {
                    inventario = convertir(snapshot, coleccion, CatalogoDocumentoMapper::mapearMaestro);
                } else {
                    publicaciones = convertir(snapshot, coleccion, CatalogoDocumentoMapper::mapearPublico);
                }
            } catch (RuntimeException e) {
                fallar(coleccion, e);
                return;
            }
            emitir();
        }

        synchronized void fallar(Coleccion coleccion, Exception error) {
            if (cancelada) return;
            Exception causa = error != null ? error : new IllegalStateException("Error de consulta sin causa");
            if (coleccion == Coleccion.INVENTARIO_MAESTRO) inventario = conError(inventario, causa);
            else publicaciones = conError(publicaciones, causa);
            emitir();
        }

        synchronized void emitir() {
            if (!cancelada) callback.onCambio(new Resultado(inventario, publicaciones));
        }

        @Override
        public void cancelar() {
            List<Suscripcion> retirar;
            synchronized (this) {
                if (cancelada) return;
                cancelada = true;
                callback = null;
                retirar = new ArrayList<>(registros);
                registros.clear();
            }
            RuntimeException fallo = null;
            for (Suscripcion registro : retirar) {
                try { registro.cancelar(); }
                catch (RuntimeException e) {
                    if (fallo == null) fallo = e;
                    else fallo.addSuppressed(e);
                }
            }
            if (fallo != null) throw fallo;
        }
    }
}
