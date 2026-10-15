package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.MetadataChanges;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Adaptador de lectura: exige un cliente ya configurado, no usa getInstance(). */
public final class CatalogoFuenteFirestore implements CatalogoFuenteLectura {
    private final FirebaseFirestore cliente;

    public CatalogoFuenteFirestore(FirebaseFirestore cliente) {
        this.cliente = Objects.requireNonNull(cliente, "El cliente debe ser proporcionado explicitamente");
    }

    @Override
    public Suscripcion observar(Coleccion coleccion, Observador observador) {
        Objects.requireNonNull(coleccion);
        Objects.requireNonNull(observador);
        // Sin where, limit ni orderBy: ADMIN necesita toda la coleccion, incluidos inactivos.
        ListenerRegistration registro = cliente.collection(coleccion.getRuta())
                .addSnapshotListener(MetadataChanges.INCLUDE, (snapshot, error) -> {
                    if (error != null) { observador.onError(error); return; }
                    if (snapshot == null) {
                        observador.onError(new IllegalStateException("Consulta sin snapshot"));
                        return;
                    }
                    List<Documento> documentos = new ArrayList<>();
                    for (DocumentSnapshot documento : snapshot.getDocuments()) {
                        documentos.add(new DocumentoFirestore(documento));
                    }
                    observador.onDatos(new Snapshot(documentos, snapshot.getMetadata().isFromCache(),
                            snapshot.getMetadata().hasPendingWrites(), true));
                });
        return registro::remove;
    }

    private static final class DocumentoFirestore implements Documento {
        private final DocumentSnapshot documento;
        // ESTIMATE: un serverTimestamp pendiente llega como Timestamp local estimado y no como null;
        // al confirmarse la escritura el listener recibe el valor real.
        private final Map<String, Object> datos;
        DocumentoFirestore(DocumentSnapshot documento) {
            this.documento = documento;
            Map<String, Object> leidos = documento.getData(ServerTimestampBehavior.ESTIMATE);
            this.datos = leidos == null ? Collections.emptyMap() : leidos;
        }
        @Override public String getId() { return documento.getId(); }
        @Override public Object get(String campo) { return datos.get(campo); }
        @Override public Set<String> getCampos() {
            return Collections.unmodifiableSet(new LinkedHashSet<>(datos.keySet()));
        }
    }
}
