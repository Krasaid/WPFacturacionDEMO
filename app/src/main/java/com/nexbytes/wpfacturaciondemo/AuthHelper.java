package com.nexbytes.wpfacturaciondemo;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.admin.ConfiguracionReciboRepository;
import com.nexbytes.wpfacturaciondemo.admin.ConfiguracionRecibo;

public class AuthHelper {

    private static final String DOMINIO_INTERNO = "@wpfacturacion.com";

    public interface LoginCallback {
        void onExito(String rol);
        void onError(String mensaje);
    }

    public void iniciarSesion(String identificador, String pin, LoginCallback callback) {
        if (identificador == null || identificador.trim().isEmpty() || pin == null || pin.trim().isEmpty()) {
            callback.onError("Ingresa tu usuario y PIN");
            return;
        }

        String email = identificador.trim().toLowerCase() + DOMINIO_INTERNO;

        FirebaseAuth.getInstance()
                .signInWithEmailAndPassword(email, pin.trim())
                .addOnSuccessListener(resultado -> {
                    FirebaseUser user = resultado.getUser();
                    if (user != null) {
                        cargarPerfil(user.getUid(), callback);
                    } else {
                        callback.onError("No se pudo obtener el usuario");
                    }
                })
                .addOnFailureListener(e -> callback.onError("Usuario o PIN incorrecto"));
    }

    /** Llena la sesión con el perfil de usuarios/{uid}; si no se puede usar, cierra la sesión de Auth. */
    public void cargarPerfil(String uid, LoginCallback callback) {
        FirebaseFirestore.getInstance().collection("usuarios").document(uid).get()
                .addOnSuccessListener(doc -> {
                    if (!doc.exists()) {
                        cerrarSesionPorError(callback, "Tu usuario no tiene perfil configurado");
                        return;
                    }

                    String estado = doc.getString("estado");
                    if (!"ACTIVO".equals(estado)) {
                        cerrarSesionPorError(callback, "Tu usuario está inactivo");
                        return;
                    }

                    String rol = doc.getString("rol");
                    String nombre = doc.getString("nombre");
                    String carritoActivoId = doc.getString("carrito_activo_id");
                    boolean debeCambiar = Boolean.TRUE.equals(doc.getBoolean("debe_cambiar_pin"));

                    SessionManager.getInstance().iniciarSesion(uid, rol, nombre, carritoActivoId, debeCambiar);

                    new ConfiguracionReciboRepository().obtener(new ConfiguracionReciboRepository.ConfigCallback() {
                        @Override
                        public void onExito(ConfiguracionRecibo config) {
                            SessionManager.getInstance().setConfiguracionRecibo(config);
                            callback.onExito(rol);
                        }

                        @Override
                        public void onError(Exception e) {
                            SessionManager.getInstance().setConfiguracionRecibo(ConfiguracionRecibo.porDefecto());
                            callback.onExito(rol);
                        }
                    });
                })
                .addOnFailureListener(e ->
                        cerrarSesionPorError(callback, "No se pudo cargar tu perfil"));
    }

    private void cerrarSesionPorError(LoginCallback callback, String mensaje) {
        FirebaseAuth.getInstance().signOut();
        callback.onError(mensaje);
    }

    public void cerrarSesion() {
        FirebaseAuth.getInstance().signOut();
        SessionManager.getInstance().limpiarSesion();
    }
}