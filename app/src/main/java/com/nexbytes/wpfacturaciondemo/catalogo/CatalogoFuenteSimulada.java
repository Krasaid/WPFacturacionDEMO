package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Fuente manual en memoria. Nunca crea clientes Firebase ni usa red o persistencia. */
public final class CatalogoFuenteSimulada implements CatalogoFuenteLectura {
    public enum Escenario {
        CARGANDO, CONFIRMADO_SERVIDOR, CACHE, NO_CONFIRMADO, ERROR_CONSULTA, DOCUMENTO_INVALIDO
    }

    private final List<Registro> registros = new ArrayList<>();

    /** La pantalla debe pasar BuildConfig.DEBUG; no hay constructor ni fallback de produccion. */
    public CatalogoFuenteSimulada(boolean depuracionHabilitada) {
        if (!depuracionHabilitada) throw new IllegalStateException("Simulacion exclusiva de depuracion");
    }

    @Override public Suscripcion observar(Coleccion coleccion, Observador observador) {
        Registro registro = new Registro(Objects.requireNonNull(coleccion), Objects.requireNonNull(observador));
        registros.add(registro);
        return () -> {
            registro.cancelado = true;
            registros.remove(registro);
        };
    }

    /** Entrega eventos solo a listeners vigentes; CARGANDO no entrega snapshots. */
    public void emitir(Escenario escenario) {
        Objects.requireNonNull(escenario);
        if (escenario == Escenario.CARGANDO) return;
        for (Registro registro : new ArrayList<>(registros)) {
            if (registro.cancelado) continue;
            if (escenario == Escenario.ERROR_CONSULTA && registro.coleccion == Coleccion.CATALOGO_PUBLICO) {
                registro.observador.onError(new IllegalStateException("DEMO: fallo simulado de lectura del catalogo"));
                continue;
            }
            List<Documento> documentos = registro.coleccion == Coleccion.INVENTARIO_MAESTRO
                    ? maestros() : publicaciones(escenario == Escenario.DOCUMENTO_INVALIDO);
            registro.observador.onDatos(new Snapshot(documentos, escenario == Escenario.CACHE,
                    false, escenario != Escenario.NO_CONFIRMADO));
        }
    }

    /** Respuesta ficticia valida al reintentar; no consulta otro servicio. */
    public void reintentar() { emitir(Escenario.CONFIRMADO_SERVIDOR); }

    public int getListenersActivos() { return registros.size(); }

    private static List<Documento> maestros() {
        return Arrays.asList(maestro("01", "DEMO · Adaptador USB-C"),
                maestro("1", "DEMO · Cargador portátil"), maestro("4", "DEMO · Cable Tipo C"),
                maestro("5", "DEMO · Batería externa"));
    }

    private static Documento maestro(String id, String nombre) {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", nombre);
        campos.put("activo", true);
        return new DocumentoLocal(id, campos);
    }

    private static List<Documento> publicaciones(boolean invalido) {
        List<Documento> documentos = new ArrayList<>();
        documentos.add(publico("1", "DEMO · Cargador portátil", false, "disponible", false, false));
        documentos.add(publico("4", "DEMO · Cable Tipo C", true, "disponible", true, invalido));
        documentos.add(publico("5", "DEMO · Batería externa", true, "agotado", false, false));
        documentos.add(publico("HUERFANO-01", "DEMO · Publicación sin maestro", false, "disponible", false, false));
        return documentos;
    }

    private static Documento publico(String id, String nombre, boolean activo,
                                      String disponibilidad, boolean destacado, boolean invalido) {
        Map<String, Object> campos = new LinkedHashMap<>();
        campos.put("nombre", nombre);
        campos.put("busqueda", nombre);
        campos.put("categoria", "Accesorios DEMO");
        campos.put("marca", "Marca DEMO");
        campos.put("conectores", Collections.singletonList("USB-C"));
        campos.put("imagen", "");
        campos.put("disponibilidad", disponibilidad);
        campos.put("destacado", destacado);
        campos.put("activo", activo);
        campos.put("orden", 1.5);
        // Constante ficticia: no es request.time ni una escritura al servidor.
        campos.put("actualizado", new Timestamp(100, 0));
        if (invalido) campos.remove("categoria");
        return new DocumentoLocal(id, campos);
    }

    private static final class DocumentoLocal implements Documento {
        private final String id;
        private final Map<String, Object> campos;
        DocumentoLocal(String id, Map<String, Object> campos) {
            this.id = id;
            this.campos = Collections.unmodifiableMap(new LinkedHashMap<>(campos));
        }
        @Override public String getId() { return id; }
        @Override public Set<String> getCampos() { return campos.keySet(); }
        @Override public Object get(String campo) { return campos.get(campo); }
    }

    private static final class Registro {
        final Coleccion coleccion;
        final Observador observador;
        boolean cancelado;
        Registro(Coleccion coleccion, Observador observador) {
            this.coleccion = coleccion;
            this.observador = observador;
        }
    }
}
