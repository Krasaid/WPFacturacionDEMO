package com.nexbytes.wpfacturaciondemo.catalogo;

import org.junit.Test;
import static org.junit.Assert.assertEquals;

/** Sin inicializacion de Firebase, usuarios reales ni red. */
public class CatalogoAccesoLecturaTest {
    private CatalogoAccesoLectura.Estado validar(boolean activa, String rol, String local,
                                                 String proyecto, String autenticado, String previo) {
        return CatalogoAccesoLectura.validar(activa, rol, local, proyecto, autenticado, previo);
    }
    @Test public void adminDelProyectoCorrectoConUidCoincidentePuedeLeer() {
        assertEquals(CatalogoAccesoLectura.Estado.PERMITIDO,
                validar(true, "ADMIN", "uid", "wpfacturacion-38e46", "uid", null));
    }
    @Test public void sesionLocalAusenteBloquea() {
        assertEquals(CatalogoAccesoLectura.Estado.SIN_ADMIN,
                validar(false, "ADMIN", "uid", "wpfacturacion-38e46", "uid", null));
    }
    @Test public void vendedorNoPuedeLeerDesdeElModulo() {
        assertEquals(CatalogoAccesoLectura.Estado.SIN_ADMIN,
                validar(true, "VENDEDOR", "uid", "wpfacturacion-38e46", "uid", null));
    }
    @Test public void rolDebeCoincidirLiteralmente() {
        for (String rol : new String[]{null, "admin", " ADMIN ", ""}) {
            assertEquals(CatalogoAccesoLectura.Estado.SIN_ADMIN,
                    validar(true, rol, "uid", "wpfacturacion-38e46", "uid", null));
        }
    }
    @Test public void firebaseNoInicializadoBloquea() {
        assertEquals(CatalogoAccesoLectura.Estado.FIREBASE_NO_DISPONIBLE,
                validar(true, "ADMIN", "uid", null, null, null));
    }
    @Test public void otroProyectoBloquea() {
        for (String proyecto : new String[]{"otro-proyecto", "", "wpfacturacion-38e46 ", "WPFACTURACION-38E46"}) {
            assertEquals(CatalogoAccesoLectura.Estado.PROYECTO_INCORRECTO,
                    validar(true, "ADMIN", "uid", proyecto, "uid", null));
        }
    }
    @Test public void usuarioFirebaseAusenteBloquea() {
        for (String uid : new String[]{null, ""}) {
            assertEquals(CatalogoAccesoLectura.Estado.SIN_USUARIO_FIREBASE,
                    validar(true, "ADMIN", "uid", "wpfacturacion-38e46", uid, null));
        }
    }
    @Test public void uidDiferenteBloquea() {
        assertEquals(CatalogoAccesoLectura.Estado.UID_NO_COINCIDE,
                validar(true, "ADMIN", "uid-local", "wpfacturacion-38e46", "uid-auth", null));
    }
    @Test public void uidLocalAusenteBloquea() {
        assertEquals(CatalogoAccesoLectura.Estado.UID_NO_COINCIDE,
                validar(true, "ADMIN", null, "wpfacturacion-38e46", "uid", null));
    }
    @Test public void idsDeUsuarioNoSeNormalizan() {
        assertEquals(CatalogoAccesoLectura.Estado.UID_NO_COINCIDE,
                validar(true, "ADMIN", "01", "wpfacturacion-38e46", "1", null));
        assertEquals(CatalogoAccesoLectura.Estado.UID_NO_COINCIDE,
                validar(true, "ADMIN", "UID", "wpfacturacion-38e46", "uid", null));
    }
    @Test public void cambioDeCuentaDuranteLecturaBloqueaLaObservacionAnterior() {
        assertEquals(CatalogoAccesoLectura.Estado.USUARIO_CAMBIO,
                validar(true, "ADMIN", "nuevo", "wpfacturacion-38e46", "nuevo", "anterior"));
    }
    @Test public void mismaCuentaDuranteLecturaSiguePermitida() {
        assertEquals(CatalogoAccesoLectura.Estado.PERMITIDO,
                validar(true, "ADMIN", "uid", "wpfacturacion-38e46", "uid", "uid"));
    }
}
