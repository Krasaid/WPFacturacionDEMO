package com.nexbytes.wpfacturaciondemo.util;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class CausaFalloTest {

    @Test
    public void sinConexion() {
        assertEquals(CausaFallo.SIN_CONEXION, CausaFallo.de("UNAVAILABLE", "Failed to get documents from server", false));
        assertEquals(CausaFallo.SIN_CONEXION, CausaFallo.de("DEADLINE_EXCEEDED", null, false));
        assertEquals(CausaFallo.SIN_CONEXION, CausaFallo.de(null, null, true));
    }

    @Test
    public void indiceEnConstruccion() {
        assertEquals(CausaFallo.INDICE_CONSTRUYENDO, CausaFallo.de("FAILED_PRECONDITION",
                "The query requires an index. That index is currently building and cannot be used yet.", false));
    }

    @Test
    public void indiceQueFaltaNoEsEnConstruccion() {
        assertEquals(CausaFallo.OTRA, CausaFallo.de("FAILED_PRECONDITION",
                "The query requires an index. You can create it here: https://console.firebase.google.com/...", false));
        assertEquals(CausaFallo.OTRA, CausaFallo.de("FAILED_PRECONDITION", null, false));
    }

    @Test
    public void sinPermiso() {
        assertEquals(CausaFallo.SIN_PERMISO, CausaFallo.de("PERMISSION_DENIED", "Missing or insufficient permissions.", false));
        assertEquals(CausaFallo.SIN_PERMISO, CausaFallo.de("UNAUTHENTICATED", null, false));
    }

    @Test
    public void otras() {
        assertEquals(CausaFallo.OTRA, CausaFallo.de("INTERNAL", "x", false));
        assertEquals(CausaFallo.OTRA, CausaFallo.de(null, null, false));
        // El código manda: un PERMISSION_DENIED no pasa a "sin conexión" aunque haya un error de red en la cadena
        assertEquals(CausaFallo.SIN_PERMISO, CausaFallo.de("PERMISSION_DENIED", null, true));
    }
}
