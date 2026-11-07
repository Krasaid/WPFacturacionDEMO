package com.nexbytes.wpfacturaciondemo.inventario;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class MovimientoMaestroTest {

    @Test public void envioYSalidaDeFusionRestanDeLaBodega() {
        assertEquals(-3, MovimientoMaestro.cantidadConSigno(MovimientoMaestro.ENVIO, 3));
        assertEquals(-4, MovimientoMaestro.cantidadConSigno(MovimientoMaestro.FUSION_SALIDA, 4));
    }

    @Test public void losDemasTiposSumanALaBodega() {
        for (String tipo : new String[]{MovimientoMaestro.CREACION, MovimientoMaestro.REACTIVACION,
                MovimientoMaestro.AGREGAR, MovimientoMaestro.RETIRO, MovimientoMaestro.ANULACION,
                MovimientoMaestro.FUSION_ENTRADA}) {
            assertEquals(tipo, 5, MovimientoMaestro.cantidadConSigno(tipo, 5));
        }
    }

    @Test public void laCreacionTieneIdFijo() {
        assertEquals("creacion", MovimientoMaestro.ID_CREACION);
    }
}
