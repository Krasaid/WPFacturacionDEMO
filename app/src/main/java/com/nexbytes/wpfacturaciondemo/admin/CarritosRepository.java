package com.nexbytes.wpfacturaciondemo.admin;

import com.google.firebase.firestore.DocumentSnapshot;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

public class CarritosRepository {

    public interface SimpleCallback {
        void onExito();
        void onError(String mensaje);
    }

    public void crearCarrito(String nombre, SimpleCallback callback) {
        FirebaseFirestore db = FirebaseFirestore.getInstance();

        // Busca el ID más alto para continuar la secuencia
        db.collection("carritos").get()
                .addOnSuccessListener(snapshot -> {
                    int maximo = 0;
                    for (DocumentSnapshot doc : snapshot.getDocuments()) {
                        String id = doc.getId();
                        if (id.startsWith("cart_")) {
                            try {
                                int numero = Integer.parseInt(id.substring(5));
                                if (numero > maximo) maximo = numero;
                            } catch (NumberFormatException ignored) { }
                        }
                    }

                    String nuevoId = String.format(Locale.US, "cart_%03d", maximo + 1);

                    Map<String, Object> carrito = new HashMap<>();
                    carrito.put("nombre", nombre.trim());
                    carrito.put("estado", "OPERATIVO");
                    carrito.put("vendedores_asignados", new ArrayList<String>());
                    carrito.put("creado_en", FieldValue.serverTimestamp());

                    db.collection("carritos").document(nuevoId)
                            .set(carrito)
                            .addOnSuccessListener(v -> callback.onExito())
                            .addOnFailureListener(e -> callback.onError(e.getMessage()));
                })
                .addOnFailureListener(e -> callback.onError("No se pudo generar el identificador"));
    }
}