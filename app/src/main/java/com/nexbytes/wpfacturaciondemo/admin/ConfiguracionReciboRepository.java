package com.nexbytes.wpfacturaciondemo.admin;

import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;

import java.util.HashMap;
import java.util.Map;

public class ConfiguracionReciboRepository {

    private static final String DOC_ID = "recibo";

    public interface ConfigCallback {
        void onExito(ConfiguracionRecibo config);
        void onError(Exception e);
    }

    public void obtener(ConfigCallback callback) {
        FirebaseFirestore.getInstance().collection("configuracion").document(DOC_ID).get()
                .addOnSuccessListener(doc -> {
                    ConfiguracionRecibo config = doc.exists()
                            ? ConfiguracionRecibo.desde(doc)
                            : ConfiguracionRecibo.porDefecto();
                    callback.onExito(config);
                })
                .addOnFailureListener(e -> {
                    callback.onExito(ConfiguracionRecibo.porDefecto());
                });
    }

    public void guardar(ConfiguracionRecibo config, InventarioRepository.SimpleCallback callback) {
        Map<String, Object> datos = new HashMap<>();
        datos.put("cabecera", config.getCabecera());
        datos.put("pie_pagina", config.getPiePagina());
        datos.put("mostrar_vendedor", config.isMostrarVendedor());
        datos.put("mostrar_carrito", config.isMostrarCarrito());
        datos.put("logo_base64", config.getLogoBase64());

        FirebaseFirestore.getInstance().collection("configuracion").document(DOC_ID)
                .set(datos, SetOptions.merge())
                .addOnSuccessListener(v -> callback.onExito())
                .addOnFailureListener(e -> callback.onError(e.getMessage()));
    }
}