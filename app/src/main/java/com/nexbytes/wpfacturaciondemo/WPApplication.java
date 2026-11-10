package com.nexbytes.wpfacturaciondemo;

import android.app.Application;
import android.util.Log;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.ModoPrueba;
import com.nexbytes.wpfacturaciondemo.util.ReporteFallos;
import com.nexbytes.wpfacturaciondemo.version.VerificadorVersion;

public class WPApplication extends Application {

    private static WPApplication instance;
    private VerificadorVersion verificadorVersion;

    @Override
    public void onCreate() {
        super.onCreate();
        instance = this;
        if (BuildConfig.USAR_EMULADOR) {
            ModoPrueba.conectar(this);
            registerActivityLifecycleCallbacks(new ModoPrueba.Aviso(R.string.modo_prueba_aviso,
                    R.color.modo_prueba_fondo, R.color.modo_prueba_texto));
        } else if (BuildConfig.AVISO_PRODUCCION) {
            // Debug compilado con -PwpProduccion=true: escribe en la base real
            registerActivityLifecycleCallbacks(new ModoPrueba.Aviso(R.string.modo_produccion_aviso,
                    R.color.modo_produccion_fondo, R.color.modo_produccion_texto));
        }
        inicializarFirebase();
        ReporteFallos.configurar();
        verificadorVersion = new VerificadorVersion(this);
        registerActivityLifecycleCallbacks(verificadorVersion);
    }

    public static WPApplication getInstance() {
        return instance;
    }

    public VerificadorVersion getVerificadorVersion() {
        return verificadorVersion;
    }

    public synchronized void inicializarFirebase() {
        if (FirebaseApp.getApps(this).isEmpty()) {
            try {
                // Primero intentamos con el google-services.json que YA EXISTE en la app
                FirebaseApp.initializeApp(this);
                if (Config.DEBUG) Log.d("WP_APP", "Firebase inicializado via google-services.json automático");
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
                    if (Config.DEBUG) Log.d("WP_APP", "Firebase inicializado con credenciales explícitas manuales");
                } catch (Exception ignored) {
                    if (Config.DEBUG) Log.e("WP_APP", "Fallo total al inicializar Firebase");
                }
            }
        }
    }
}