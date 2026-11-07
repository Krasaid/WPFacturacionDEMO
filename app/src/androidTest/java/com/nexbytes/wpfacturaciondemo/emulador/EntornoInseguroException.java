package com.nexbytes.wpfacturaciondemo.emulador;

/** Una instancia de Firebase podría llegar a producción: la prueba no debe continuar. */
public final class EntornoInseguroException extends RuntimeException {
    public EntornoInseguroException(String mensaje) {
        super(mensaje);
    }
}
