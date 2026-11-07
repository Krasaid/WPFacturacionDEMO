package com.nexbytes.wpfacturaciondemo.version;

/** Detecta cuándo la app vuelve a primer plano a partir de las actividades iniciadas. */
final class ContadorPrimerPlano {

    private int iniciadas;
    private boolean cambiandoConfiguracion;

    /** Devuelve true si la app estaba en segundo plano. Rotar la pantalla no cuenta. */
    boolean alIniciar() {
        iniciadas++;
        if (cambiandoConfiguracion) {
            cambiandoConfiguracion = false;
            return false;
        }
        return iniciadas == 1;
    }

    void alDetener(boolean cambioDeConfiguracion) {
        iniciadas--;
        cambiandoConfiguracion = cambioDeConfiguracion;
    }

    boolean enPrimerPlano() {
        return iniciadas > 0;
    }
}
