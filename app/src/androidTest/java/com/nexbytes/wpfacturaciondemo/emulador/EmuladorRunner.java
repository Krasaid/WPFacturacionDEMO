package com.nexbytes.wpfacturaciondemo.emulador;

import android.app.Application;
import android.os.Bundle;

import androidx.test.runner.AndroidJUnitRunner;

/**
 * Antes de cualquier prueba, deja la instancia por defecto de Firebase en el proyecto demo y en
 * el emulador. La app la inicializa con google-services.json, es decir, con producción.
 *
 * Teléfono real: -Pandroid.testInstrumentationRunnerArguments.emulador_host=127.0.0.1
 */
public final class EmuladorRunner extends AndroidJUnitRunner {

    private String host;

    @Override
    public void onCreate(Bundle argumentos) {
        host = argumentos != null ? argumentos.getString("emulador_host") : null;
        super.onCreate(argumentos);
    }

    @Override
    public void callApplicationOnCreate(Application app) {
        super.callApplicationOnCreate(app);
        EntornoEmulador.configurarInstanciaPorDefecto(app, host);
    }
}
