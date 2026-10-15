package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Contrato de lectura inyectable, sin dependencia de un cliente Firebase global. */
public interface CatalogoFuenteLectura {
    enum Coleccion {
        INVENTARIO_MAESTRO("inventario_maestro"), CATALOGO_PUBLICO("catalogo_publico");
        private final String ruta;
        Coleccion(String ruta) { this.ruta = ruta; }
        public String getRuta() { return ruta; }
    }

    interface Documento {
        String getId();
        Set<String> getCampos();
        Object get(String campo);
    }

    interface Observador {
        void onDatos(Snapshot snapshot);
        void onError(Exception error);
    }

    interface Suscripcion {
        void cancelar();
    }

    /** completo exige la coleccion entera: una fuente paginada no puede marcarlo antes. */
    final class Snapshot {
        private final List<Documento> documentos;
        private final boolean desdeCache, escriturasPendientes, completo;

        public Snapshot(List<Documento> documentos, boolean desdeCache,
                        boolean escriturasPendientes, boolean completo) {
            this.documentos = Collections.unmodifiableList(new ArrayList<>(Objects.requireNonNull(documentos)));
            this.desdeCache = desdeCache;
            this.escriturasPendientes = escriturasPendientes;
            this.completo = completo;
        }

        public List<Documento> getDocumentos() { return documentos; }
        public boolean isDesdeCache() { return desdeCache; }
        public boolean hasEscriturasPendientes() { return escriturasPendientes; }
        public boolean isCompleto() { return completo; }
    }

    /** Solo inicia la lectura al invocarlo; devuelve la cancelacion de esa observacion. */
    Suscripcion observar(Coleccion coleccion, Observador observador);
}
