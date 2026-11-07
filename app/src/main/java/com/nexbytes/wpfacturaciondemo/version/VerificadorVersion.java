package com.nexbytes.wpfacturaciondemo.version;

import android.app.Activity;
import android.app.Application;
import android.content.Intent;
import android.os.Bundle;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.nexbytes.wpfacturaciondemo.BuildConfig;

/**
 * Compara la versión instalada con configuracion/app después del login y al volver a primer plano.
 * La lectura no detiene la app: si no se puede leer, no bloquea.
 */
public final class VerificadorVersion implements Application.ActivityLifecycleCallbacks {

    private final Application app;
    private final ContadorPrimerPlano primerPlano = new ContadorPrimerPlano();
    private boolean verificando;

    public VerificadorVersion(Application app) {
        this.app = app;
    }

    public void verificar() {
        if (verificando || !hayUsuario()) return;
        verificando = true;
        new VersionMinimaRepository().debeBloquear(BuildConfig.VERSION_CODE, bloquear -> {
            verificando = false;
            if (bloquear && primerPlano.enPrimerPlano() && hayUsuario()) {
                mostrarBloqueo();
            }
        });
    }

    /** Las reglas exigen usuario autenticado para leer configuracion. */
    private boolean hayUsuario() {
        return !FirebaseApp.getApps(app).isEmpty()
                && FirebaseAuth.getInstance().getCurrentUser() != null;
    }

    private void mostrarBloqueo() {
        Intent intent = new Intent(app, BloqueoVersionActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        app.startActivity(intent);
    }

    @Override
    public void onActivityStarted(@NonNull Activity activity) {
        if (primerPlano.alIniciar()) {
            verificar();
        }
    }

    @Override
    public void onActivityStopped(@NonNull Activity activity) {
        primerPlano.alDetener(activity.isChangingConfigurations());
    }

    @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle estado) {}
    @Override public void onActivityResumed(@NonNull Activity activity) {}
    @Override public void onActivityPaused(@NonNull Activity activity) {}
    @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle estado) {}
    @Override public void onActivityDestroyed(@NonNull Activity activity) {}
}
