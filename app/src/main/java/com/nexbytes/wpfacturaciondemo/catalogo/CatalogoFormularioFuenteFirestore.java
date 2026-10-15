package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.android.gms.tasks.Task;
import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Suscripcion;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Dos get por ID, nunca consultas de colecciones completas ni operaciones de escritura. */
public final class CatalogoFormularioFuenteFirestore implements CatalogoFormularioLectura.Fuente {
    private final FirebaseFirestore cliente;
    public CatalogoFormularioFuenteFirestore(FirebaseFirestore cliente) { this.cliente = Objects.requireNonNull(cliente); }

    @Override public Suscripcion leer(String id, CatalogoFormularioLectura.Respuesta respuesta) {
        if (!CatalogoFormularioLectura.idValido(id)) throw new IllegalArgumentException("ID original invalido");
        // Los get no son cancelables en el SDK. Se retira el callback y se ignoran resultados tardios.
        Entrega entrega = new Entrega(respuesta);
        Task<DocumentSnapshot> maestro = cliente.collection("inventario_maestro").document(id).get(Source.SERVER);
        Task<DocumentSnapshot> publico = cliente.collection("catalogo_publico").document(id).get(Source.SERVER);
        Tasks.whenAllSuccess(Arrays.asList(maestro, publico)).addOnSuccessListener(resultados -> {
            DocumentSnapshot m = maestro.getResult(), p = publico.getResult();
            entrega.datos(m.exists() ? new DocumentoFirestore(m) : null,
                    p.exists() ? new DocumentoFirestore(p) : null,
                    !m.getMetadata().isFromCache() && !p.getMetadata().isFromCache()
                            && !m.getMetadata().hasPendingWrites() && !p.getMetadata().hasPendingWrites());
        }).addOnFailureListener(error -> entrega.error(maestro.getException() != null
                ? maestro.getException() : publico.getException() != null ? publico.getException() : error));
        return entrega;
    }
    private static final class Entrega implements Suscripcion {
        private CatalogoFormularioLectura.Respuesta respuesta;
        Entrega(CatalogoFormularioLectura.Respuesta respuesta) { this.respuesta = Objects.requireNonNull(respuesta); }
        synchronized void datos(Documento maestro, Documento publico, boolean confirmados) {
            if (respuesta != null) respuesta.onDatos(maestro, publico, confirmados);
            respuesta = null;
        }
        synchronized void error(Exception error) {
            if (respuesta != null) respuesta.onError(error);
            respuesta = null;
        }
        @Override public synchronized void cancelar() { respuesta = null; }
    }
    private static final class DocumentoFirestore implements Documento {
        private final DocumentSnapshot documento;
        DocumentoFirestore(DocumentSnapshot documento) { this.documento = documento; }
        @Override public String getId() { return documento.getId(); }
        @Override public Object get(String campo) { return documento.get(campo); }
        @Override public Set<String> getCampos() {
            Map<String, Object> datos = documento.getData();
            return datos == null ? Collections.emptySet() : new LinkedHashSet<>(datos.keySet());
        }
    }
}
