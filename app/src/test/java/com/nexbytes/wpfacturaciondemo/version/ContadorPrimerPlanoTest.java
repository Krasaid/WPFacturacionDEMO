package com.nexbytes.wpfacturaciondemo.version;

import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ContadorPrimerPlanoTest {

    private final ContadorPrimerPlano contador = new ContadorPrimerPlano();

    @Test public void laPrimeraActividadEsEntrarAPrimerPlano() {
        assertTrue(contador.alIniciar());
        assertTrue(contador.enPrimerPlano());
    }

    @Test public void pasarDeUnaActividadAOtraNoCuenta() {
        contador.alIniciar();
        assertFalse(contador.alIniciar());
        contador.alDetener(false);
        assertTrue(contador.enPrimerPlano());
    }

    @Test public void volverDeSegundoPlanoCuenta() {
        contador.alIniciar();
        contador.alDetener(false);
        assertFalse(contador.enPrimerPlano());
        assertTrue(contador.alIniciar());
    }

    @Test public void rotarLaPantallaNoCuenta() {
        contador.alIniciar();
        contador.alDetener(true);
        assertFalse(contador.alIniciar());
    }

    @Test public void trasRotarVolverDeSegundoPlanoSiCuenta() {
        contador.alIniciar();
        contador.alDetener(true);
        contador.alIniciar();
        contador.alDetener(false);
        assertTrue(contador.alIniciar());
    }
}
