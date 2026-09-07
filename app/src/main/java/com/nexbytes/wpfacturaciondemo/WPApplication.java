package com.nexbytes.wpfacturaciondemo;

import android.app.Application;
import android.util.Log;

import androidx.appcompat.app.AppCompatDelegate;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;

public class WPApplication extends Application {

    private static WPApplication instance;

    @Override
    public void onCreate() {
        super.onCreate();
        AppCompatDelegate.setDefaultNightMode(AppCompatDelegate.MODE_NIGHT_NO);
        instance = this;
        inicializarFirebase();
    }

    public static WPApplication getInstance() {
        return instance;
    }

    public synchronized void inicializarFirebase() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            try {
                // Primero intentamos con el google-services.json que YA EXISTE en la app
                FirebaseApp.initializeApp(this);
                Log.d("WP_APP", "Firebase inicializado via google-services.json automático");
            } catch (Exception e) {
                // Solo si falla (no debería, ya que el plugin de google-services inyecta los recursos)
                // usamos las credenciales duras, pero con los valores correctos de producción.
                try {
                    FirebaseOptions options = new FirebaseOptions.Builder()
                            .setProjectId("wpfacturacion-38e46")
                            .setApplicationId("1:803832944029:android:b900dffbcbc6c486b0cb74")
                            .setApiKey("AIzaSyBeAXQjgy5APCEylMWmxrTF08NkDqaXE3s")
                            .build();
                    FirebaseApp.initializeApp(this, options);
                    Log.d("WP_APP", "Firebase inicializado con credenciales explícitas manuales");
                } catch (Exception ignored) {
                    Log.e("WP_APP", "Fallo total al inicializar Firebase");
                }
            }
        }
    }
}