package com.nexbytes.wpfacturaciondemo.version;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class VersionMinimaTest {

    @Test public void bloqueaSiLaMinimaEsMayorQueLaInstalada() {
        assertTrue(VersionMinima.debeBloquear(2, 3L));
    }

    @Test public void noBloqueaSiLaMinimaEsIgual() {
        assertFalse(VersionMinima.debeBloquear(2, 2L));
    }

    @Test public void noBloqueaSiLaMinimaEsMenor() {
        assertFalse(VersionMinima.debeBloquear(2, 1L));
    }

    @Test public void aceptaNumerosGuardadosComoDecimal() {
        assertTrue(VersionMinima.debeBloquear(2, 3.0));
        assertFalse(VersionMinima.debeBloquear(2, 2.0));
    }

    @Test public void noBloqueaSiFaltaElCampo() {
        assertFalse(VersionMinima.debeBloquear(2, null));
    }

    @Test public void noBloqueaSiElValorNoEsNumero() {
        assertFalse(VersionMinima.debeBloquear(2, "3"));
        assertFalse(VersionMinima.debeBloquear(2, true));
    }

    @Test public void noBloqueaConNaN() {
        assertFalse(VersionMinima.debeBloquear(2, Double.NaN));
    }
}
