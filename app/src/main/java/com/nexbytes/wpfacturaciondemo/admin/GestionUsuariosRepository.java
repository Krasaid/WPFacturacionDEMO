package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;

import androidx.annotation.Nullable;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthInvalidCredentialsException;
import com.google.firebase.auth.FirebaseAuthUserCollisionException;
import com.google.firebase.auth.FirebaseAuthWeakPasswordException;
import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.ListenerRegistration;
import com.google.firebase.firestore.WriteBatch;
import com.nexbytes.wpfacturaciondemo.util.ModoPrueba;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

public class GestionUsuariosRepository {

    public static final String PIN_TEMPORAL = "123456";
    private static final String APP_SECUNDARIA = "gestionUsuarios";
    private static final String DOMINIO = "@wpfacturacion.com";

    public interface UsuarioCallback {
        void onExito(String uid);
        void onError(String mensaje);
    }

    public interface UsuariosCallback {
        void onCambio(List<Usuario> usuarios);
        void onError(Exception e);
    }

    public interface SimpleCallback {
        void onExito();
        void onError(String mensaje);
    }

    public ListenerRegistration observarUsuarios(UsuariosCallback callback) {
        return FirebaseFirestore.getInstance().collection("usuarios")
                .addSnapshotListener((snapshot, error) -> {
                    if (error != null) { callback.onError(error); return; }
                    List<Usuario> usuarios = new ArrayList<>();
                    if (snapshot != null) {
                        for (DocumentSnapshot doc : snapshot.getDocuments()) {
                            usuarios.add(Usuario.desde(doc));
                        }
                    }
                    callback.onCambio(usuarios);
                });
    }

    public void crearUsuario(Context context, String identificador, String nombre,
                              String rol, @Nullable String carritoId, UsuarioCallback callback) {

        FirebaseApp appPrincipal = FirebaseApp.getInstance();
        FirebaseApp appSecundaria;

        try {
            appSecundaria = FirebaseApp.getInstance(APP_SECUNDARIA);
        } catch (IllegalStateException e) {
            appSecundaria = FirebaseApp.initializeApp(
                    context.getApplicationContext(),
                    appPrincipal.getOptions(),
                    APP_SECUNDARIA);
        }

        FirebaseAuth authSecundaria = FirebaseAuth.getInstance(appSecundaria);
        ModoPrueba.conectarAuth(authSecundaria);
        String email = identificador.trim().toLowerCase(Locale.ROOT) + DOMINIO;

        authSecundaria.createUserWithEmailAndPassword(email, PIN_TEMPORAL)
                .addOnSuccessListener(resultado -> {
                    String uid = resultado.getUser() != null ? resultado.getUser().getUid() : "";
                    authSecundaria.signOut();
                    crearPerfilFirestore(uid, identificador, nombre, rol, carritoId, callback);
                })
                .addOnFailureListener(e -> {
                    authSecundaria.signOut();
                    callback.onError(traducirErrorAuth(e));
                });
    }

    private void crearPerfilFirestore(String uid, String identificador, String nombre,
                                       String rol, @Nullable String carritoId,
                                       UsuarioCallback callback) {
        Map<String, Object> perfil = new HashMap<>();
        perfil.put("identificador", identificador.trim().toLowerCase(Locale.ROOT));
        perfil.put("nombre", nombre.trim());
        perfil.put("rol", rol);
        perfil.put("estado", "ACTIVO");
        perfil.put("carrito_activo_id", carritoId);
        perfil.put("creado_en", FieldValue.serverTimestamp());
        perfil.put("debe_cambiar_pin", true);

        FirebaseFirestore.getInstance().collection("usuarios").document(uid)
                .set(perfil)
                .addOnSuccessListener(v -> {
                    if (carritoId != null && !carritoId.trim().isEmpty() && !"null".equals(carritoId.trim())) {
                        asignarVendedorACarrito(uid, carritoId);
                    }
                    callback.onExito(uid);
                })
                .addOnFailureListener(e -> callback.onError(
                        "Usuario creado en Auth pero falló el perfil: " + e.getMessage()));
    }

    private void asignarVendedorACarrito(String uid, String carritoId) {
        if (carritoId != null && !carritoId.trim().isEmpty() && !"null".equals(carritoId.trim())) {
            FirebaseFirestore.getInstance().collection("carritos").document(carritoId)
                    .update("vendedores_asignados", FieldValue.arrayUnion(uid));
        }
    }

    public void cambiarEstado(String uid, boolean activar, SimpleCallback callback) {
        FirebaseFirestore.getInstance().collection("usuarios").document(uid)
                .update("estado", activar ? "ACTIVO" : "INACTIVO")
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    public void reasignarCarrito(String uid, @Nullable String carritoNuevoId,
                                  @Nullable String carritoAnteriorId, SimpleCallback callback) {
        editarUsuario(uid, "", carritoNuevoId, carritoAnteriorId, callback);
    }

    /** Edita nombre y carrito en una sola operación atómica. */
    public void editarUsuario(String uid, String nombreNuevo, @Nullable String carritoNuevoId,
                               @Nullable String carritoAnteriorId, SimpleCallback callback) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();
        WriteBatch batch = db.batch();

        Map<String, Object> cambios = new HashMap<>();
        if (nombreNuevo != null && !nombreNuevo.trim().isEmpty()) {
            cambios.put("nombre", nombreNuevo.trim());
        }
        cambios.put("carrito_activo_id", carritoNuevoId);
        batch.update(db.collection("usuarios").document(uid), cambios);

        boolean anteriorValido = carritoAnteriorId != null
                && !carritoAnteriorId.trim().isEmpty()
                && !"null".equals(carritoAnteriorId.trim());

        // Saca al vendedor del carrito anterior, sin afectar a los demás
        if (anteriorValido && !carritoAnteriorId.equals(carritoNuevoId)) {
            batch.update(db.collection("carritos").document(carritoAnteriorId),
                    "vendedores_asignados", FieldValue.arrayRemove(uid));
        }

        // Lo agrega al nuevo
        if (carritoNuevoId != null && !carritoNuevoId.equals(carritoAnteriorId)) {
            batch.update(db.collection("carritos").document(carritoNuevoId),
                    "vendedores_asignados", FieldValue.arrayUnion(uid));
        }

        batch.commit()
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }

    private String traducirErrorAuth(Exception e) {
        if (e instanceof FirebaseAuthUserCollisionException) {
            return "Ya existe un usuario con ese identificador";
        }
        if (e instanceof FirebaseAuthWeakPasswordException) {
            return "El PIN debe tener al menos 6 dígitos";
        }
        if (e instanceof FirebaseAuthInvalidCredentialsException) {
            return "El identificador tiene caracteres no válidos";
        }
        return "No se pudo crear el usuario";
    }
}