package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.PRECIO;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.reportar;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import android.os.SystemClock;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.firebase.firestore.Source;

import org.junit.After;
import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

/**
 * El emulador "se apaga" a mitad de una venta: {@link PuenteFirestore} corta la conexión del
 * vendedor justo antes de que el commit llegue, o justo después (la venta se guarda y la respuesta
 * se pierde). En los dos casos la app debe tratarla como sin confirmar, y el reintento con el mismo
 * id deja una sola venta y un solo descuento de stock.
 */
@RunWith(AndroidJUnit4.class)
public class VentaSinConfirmarTest {

    private static final String SKU = "VSC";
    private static final String NOMBRE = "Raqueta Sin Confirmar";
    /** Solo aparece en el commit de crearTicket (campo de ventas/{id}). */
    private static final String MARCA_COMMIT = "resumen_productos";
    private static final long ESPERA_CORTE_S = 60;
    private static final long ESPERA_RECONEXION_MS = 90_000;

    private PuenteFirestore puente;
    private Actor vendedor;
    private String reconexion = "";

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
        BancoPruebas.producto(SKU, NOMBRE, 20);
        assertTrue(admin.enviar(SKU, CARRITO_1, 10).ok);
        puente = new PuenteFirestore(MARCA_COMMIT);
        vendedor = BancoPruebas.porPuente(vendedor1, puente);
        vendedor.usarCarrito(CARRITO_1);
    }

    @After
    public void limpiar() {
        if (puente != null) puente.close();
        if (vendedor != null) {
            vendedor.firebase.auth.signOut();
            vendedor.firebase.firestore.getApp().delete();
        }
    }

    @Test
    public void corteAntesDelCommit() throws Exception {
        String ventaId = vendedor.ventas.nuevoIdVenta();
        puente.cortarEn(PuenteFirestore.Corte.ANTES_DEL_COMMIT);

        Actor.Resultado cobro = vendedor.vender(ventaId, SKU, NOMBRE, PRECIO, 3);
        assertTrue("El puente no vio el commit", puente.esperarCorte(ESPERA_CORTE_S));
        assertFalse(cobro.ok);
        assertTrue("Debió quedar sin confirmar: " + cobro.detalle, cobro.detalle.startsWith("sin confirmar"));
        assertFalse("La venta no debió llegar", Estado.documento("ventas", ventaId).exists());
        assertEquals(10L, Estado.carrito(CARRITO_1, SKU));
        assertEquals("sin respuesta", vendedor.comprobarVenta(ventaId).detalle);

        puente.encender();
        assertEquals("no guardada", comprobarCuandoVuelvaLaConexion(ventaId));
        Actor.Resultado reintento = vendedor.vender(ventaId, SKU, NOMBRE, PRECIO, 3);
        assertTrue(String.valueOf(reintento), reintento.ok);

        comprobarUnaSolaVenta(ventaId, 7);
        reportar("Venta: emulador apagado antes del commit", "sin confirmar; el reintento la guarda una vez",
                cobro.detalle.split("\n")[0] + " -> reconecta en " + reconexion + " -> " + reintento + "; carrito " + Estado.carrito(CARRITO_1, SKU), "OK");
    }

    @Test
    public void corteDespuesDelCommit() throws Exception {
        String ventaId = vendedor.ventas.nuevoIdVenta();
        puente.cortarEn(PuenteFirestore.Corte.DESPUES_DEL_COMMIT);

        Actor.Resultado cobro = vendedor.vender(ventaId, SKU, NOMBRE, PRECIO, 3);
        assertTrue("El puente no vio el commit", puente.esperarCorte(ESPERA_CORTE_S));
        assertFalse(cobro.ok);
        assertTrue("Debió quedar sin confirmar: " + cobro.detalle, cobro.detalle.startsWith("sin confirmar"));
        // La venta sí llegó: el teléfono no lo sabe
        assertTrue("El commit debió aplicarse", Estado.documento("ventas", ventaId).exists());
        assertEquals("sin respuesta", vendedor.comprobarVenta(ventaId).detalle);

        puente.encender();
        assertEquals("guardada", comprobarCuandoVuelvaLaConexion(ventaId));
        Actor.Resultado reintento = vendedor.vender(ventaId, SKU, NOMBRE, PRECIO, 3);
        assertTrue(String.valueOf(reintento), reintento.ok);

        comprobarUnaSolaVenta(ventaId, 7);
        reportar("Venta: emulador apagado después del commit", "sin confirmar; el reintento no la repite",
                cobro.detalle.split("\n")[0] + " -> reconecta en " + reconexion + " -> " + reintento + "; carrito " + Estado.carrito(CARRITO_1, SKU), "OK");
    }

    /**
     * La venta llega, se pierde la respuesta y los reintentos del SDK reciben INTERNAL: el SDK se
     * rinde con un código que no es de red. Antes de fix/venta-sin-confirmar esto se trataba como
     * un error común y el vendedor podía cambiar el ticket y cobrar de nuevo.
     */
    @Test
    public void corteDespuesDelCommitConErrorInterno() throws Exception {
        String ventaId = vendedor.ventas.nuevoIdVenta();
        puente.cortarEn(PuenteFirestore.Corte.DESPUES_DEL_COMMIT_Y_ERROR_INTERNO);

        Actor.Resultado cobro = vendedor.vender(ventaId, SKU, NOMBRE, PRECIO, 3);
        assertTrue("El puente no vio el commit", puente.esperarCorte(ESPERA_CORTE_S));
        assertFalse(cobro.ok);
        assertTrue("Se esperaba INTERNAL: " + cobro.detalle, cobro.detalle.contains("INTERNAL"));
        assertTrue("Debió quedar sin confirmar: " + cobro.detalle, cobro.detalle.startsWith("sin confirmar"));
        assertTrue("El commit debió aplicarse", Estado.documento("ventas", ventaId).exists());

        puente.encender();
        assertEquals("guardada", comprobarCuandoVuelvaLaConexion(ventaId));
        Actor.Resultado reintento = vendedor.vender(ventaId, SKU, NOMBRE, PRECIO, 3);
        assertTrue(String.valueOf(reintento), reintento.ok);

        comprobarUnaSolaVenta(ventaId, 7);
        reportar("Venta: respuesta perdida y luego error interno", "sin confirmar; el reintento no la repite",
                cobro.detalle.split("\n")[0] + " -> reconecta en " + reconexion + " -> " + reintento + "; carrito "
                        + Estado.carrito(CARRITO_1, SKU), "OK");
    }

    @Test
    public void stockInsuficienteEsRechazoDefinitivo() throws Exception {
        Actor.Resultado cobro = vendedor.vender(vendedor.ventas.nuevoIdVenta(), SKU, NOMBRE, PRECIO, 50);
        assertFalse(cobro.ok);
        assertTrue("Debió ser un rechazo: " + cobro.detalle, cobro.detalle.startsWith("rechazada"));
        assertEquals(10L, Estado.carrito(CARRITO_1, SKU));
    }

    /** Al volver la señal el SDK tarda en reconectar: como el vendedor, se pregunta otra vez. */
    private String comprobarCuandoVuelvaLaConexion(String ventaId) {
        long limite = SystemClock.elapsedRealtime() + ESPERA_RECONEXION_MS;
        int intentos = 0;
        while (true) {
            intentos++;
            Actor.Resultado r = vendedor.comprobarVenta(ventaId);
            if (r.ok) {
                reconexion = intentos + " consultas";
                return r.detalle;
            }
            assertTrue("Sin reconexión tras " + intentos + " consultas", SystemClock.elapsedRealtime() < limite);
            SystemClock.sleep(1000);
        }
    }

    private static void comprobarUnaSolaVenta(String ventaId, long quedan) throws Exception {
        assertEquals(quedan, Estado.carrito(CARRITO_1, SKU));
        assertEquals(1, EntornoEmulador.esperar(admin.firebase.firestore.collection("ventas").get(Source.SERVER)).size());
        long movimientosVenta = Estado.movimientos(CARRITO_1).stream().filter(m -> "VENTA".equals(m.tipo)).count();
        assertEquals(1L, movimientosVenta);
        assertEquals(10L - quedan, Estado.vendidasNoAnuladas());
        assertTrue(Estado.documento("ventas", ventaId).exists());
    }
}
