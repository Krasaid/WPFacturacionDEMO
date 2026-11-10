package com.nexbytes.wpfacturaciondemo.inventario;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

import org.junit.Test;

public class VersionAppTest {

    @Test
    public void usaElNombreGuardado() {
        assertEquals("2.2.0", VersionApp.nombre(4L, "2.2.0"));
        assertEquals("2.1.0", VersionApp.nombre(3L, " 2.1.0 "));
    }

    @Test
    public void sinNombreUsaLaTabla() {
        assertEquals("2.0.0", VersionApp.nombre(2L, null));
        assertEquals("2.0.0", VersionApp.nombre(2L, ""));
    }

    @Test
    public void codigoDesconocidoSinNombreEsNull() {
        assertNull(VersionApp.nombre(9L, null));
        assertNull(VersionApp.nombre(null, null));
    }
}
