package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Un solo escritor para todas las instancias del formulario, incluso durante recreacion. */
public final class CatalogoTrabajoLocal {
    public static final ExecutorService IO = Executors.newSingleThreadExecutor(r -> {
        Thread hilo = new Thread(r, "catalogo-preparacion-io");
        hilo.setDaemon(true);
        return hilo;
    });
    private CatalogoTrabajoLocal() { }
}
