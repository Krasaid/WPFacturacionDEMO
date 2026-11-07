package com.nexbytes.wpfacturaciondemo.version;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.Source;

public class VersionMinimaRepository {

    private static final String COLECCION = "configuracion";
    private static final String DOC_ID = "app";
    private static final String CAMPO = "version_minima";

    public interface VersionCallback {
        void onResultado(boolean bloquear);
    }

    private final FirebaseFirestore db;

    public VersionMinimaRepository() {
        this(FirebaseFirestore.getInstance());
    }

    public VersionMinimaRepository(FirebaseFirestore db) {
        this.db = db;
    }

    /** Lee del servidor: sin red no debe bloquear, ni siquiera con un valor guardado en caché. */
    public void debeBloquear(int versionApp, VersionCallback callback) {
        db.collection(COLECCION).document(DOC_ID).get(Source.SERVER)
                .addOnCompleteListener(tarea -> callback.onResultado(tarea.isSuccessful()
                        && VersionMinima.debeBloquear(versionApp, tarea.getResult().get(CAMPO))));
    }
}
