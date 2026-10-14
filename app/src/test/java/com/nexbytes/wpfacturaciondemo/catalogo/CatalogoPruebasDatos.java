package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Coleccion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Fuente y documentos en memoria: nunca crea un cliente Firebase. */
final class CatalogoPruebasDatos {
    private CatalogoPruebasDatos() { }

    static Map<String, Object> datosPublicos(boolean activo) {
        Map<String, Object> datos = new HashMap<>();
        datos.put("nombre", "Producto de prueba");
        datos.put("busqueda", "producto de prueba");
        datos.put("categoria", "Cables");
        datos.put("marca", "Marca local");
        datos.put("conectores", Arrays.asList("USB-C", "USB-A"));
        datos.put("imagen", "imagenes/prueba.webp");
        datos.put("disponibilidad", "agotado");
        datos.put("destacado", true);
        datos.put("activo", activo);
        datos.put("orden", 2.75);
        datos.put("actualizado", new Timestamp(100L, 123));
        return datos;
    }

    static Documento documento(String id, Map<String, Object> datos) {
        Map<String, Object> copia = new HashMap<>(datos);
        return new Documento() {
            @Override public String getId() { return id; }
            @Override public Set<String> getCampos() { return Collections.unmodifiableSet(copia.keySet()); }
            @Override public Object get(String campo) { return copia.get(campo); }
        };
    }

    static Documento maestro(String id, boolean activo) {
        Map<String, Object> datos = new HashMap<>();
        datos.put("nombre", "Maestro " + id);
        datos.put("activo", activo);
        return documento(id, datos);
    }

    static Documento publico(String id, boolean activo) { return documento(id, datosPublicos(activo)); }

    static final class Fuente implements CatalogoFuenteLectura {
        final List<Registro> registros = new ArrayList<>();
        Coleccion falloAlRegistrar;

        @Override public Suscripcion observar(Coleccion coleccion, Observador observador) {
            if (coleccion == falloAlRegistrar) throw new IllegalStateException("Fallo de registro local");
            Registro registro = new Registro(coleccion, observador);
            registros.add(registro);
            return () -> {
                registro.cancelaciones++;
                if (registro.falloAlCancelar) throw new IllegalStateException("Fallo de cancelacion local");
            };
        }

        void datos(Coleccion coleccion, boolean cache, boolean pendientes, boolean completo, Documento... documentos) {
            Snapshot snapshot = new Snapshot(Arrays.asList(documentos), cache, pendientes, completo);
            for (Registro registro : new ArrayList<>(registros)) {
                if (registro.coleccion == coleccion && registro.cancelaciones == 0) registro.observador.onDatos(snapshot);
            }
        }

        void servidor(Coleccion coleccion, Documento... documentos) { datos(coleccion, false, false, true, documentos); }

        void error(Coleccion coleccion, Exception error) {
            for (Registro registro : new ArrayList<>(registros)) {
                if (registro.coleccion == coleccion && registro.cancelaciones == 0) registro.observador.onError(error);
            }
        }
    }

    static final class Registro {
        final Coleccion coleccion;
        final CatalogoFuenteLectura.Observador observador;
        int cancelaciones;
        boolean falloAlCancelar;
        Registro(Coleccion coleccion, CatalogoFuenteLectura.Observador observador) {
            this.coleccion = coleccion;
            this.observador = observador;
        }
    }
}
