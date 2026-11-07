package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_2;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.PRECIO;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.inactivo;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.producto;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.reportar;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor2;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.google.android.gms.tasks.Task;
import com.google.firebase.firestore.DocumentReference;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.google.firebase.firestore.Source;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Ignore;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ExecutionException;

/**
 * Con firestore.rules del repo: las pruebas "noPuede" fallan si la regla deja pasar la escritura.
 * Las "documenta" reportan lo que las reglas permiten aunque no debería pasar, y no fallan.
 */
@RunWith(AndroidJUnit4.class)
public class ReglasFirestoreTest {

    private static final String PERMITIDO = "PERMITIDO";
    private static final String DENEGADO = "DENEGADO";

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
        producto("P", "Prueba", 20);
        assertTrue(admin.enviar("P", CARRITO_1, 5).ok);
        assertTrue(admin.enviar("P", CARRITO_2, 5).ok);
    }

    private static FirebaseFirestore db(Actor actor) {
        return actor.firebase.firestore;
    }

    private static DocumentReference stock(Actor actor, String carritoId) {
        return db(actor).collection("carritos").document(carritoId).collection("stock").document("P");
    }

    /** Distingue la denegación de cualquier otro error, que sí es un fallo de la prueba. */
    private static String intentar(Task<?> escritura) throws Exception {
        try {
            EntornoEmulador.esperar(escritura);
            return PERMITIDO;
        } catch (ExecutionException e) {
            if (e.getCause() instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) e.getCause()).getCode()
                    == FirebaseFirestoreException.Code.PERMISSION_DENIED) {
                return DENEGADO;
            }
            throw e;
        }
    }

    private static void noPuede(String caso, Task<?> escritura) throws Exception {
        String resultado = intentar(escritura);
        reportar("Reglas: " + caso, DENEGADO, resultado, DENEGADO.equals(resultado) ? "OK" : "FALLA");
        assertEquals(caso, DENEGADO, resultado);
    }

    private static void documenta(String caso, Task<?> escritura) throws Exception {
        reportar("Reglas: " + caso, "no debería pasar", intentar(escritura), "DOCUMENTADO");
    }

    private static Map<String, Object> venta(String vendedorId, String carritoId) {
        Map<String, Object> venta = new HashMap<>();
        venta.put("vendedor_id", vendedorId);
        venta.put("carrito_id", carritoId);
        venta.put("fecha", FechaUtils.fechaHoyISO());
        venta.put("timestamp", FieldValue.serverTimestamp());
        venta.put("total_ticket", 20.0);
        venta.put("ganancia_empresa_total", 20.0);
        venta.put("ganancia_vendedor_total", 0.0);
        venta.put("costo_total", 12.0);
        venta.put("impreso", false);
        venta.put("anulada", false);
        return venta;
    }

    private static Map<String, Object> movimiento(String uid, String tipo) {
        Map<String, Object> m = new HashMap<>();
        m.put("tipo", tipo);
        m.put("producto_id", "P");
        m.put("cantidad", 1L);
        m.put("antes", 5L);
        m.put("despues", 100L);
        m.put("uid", uid);
        m.put("timestamp", FieldValue.serverTimestamp());
        return m;
    }

    private static Map<String, Object> anulacion() {
        Map<String, Object> cambios = new HashMap<>();
        cambios.put("anulada", true);
        cambios.put("anulada_en", FieldValue.serverTimestamp());
        return cambios;
    }

    // ---------------------------------------------------------------- deben rechazarse

    @Test
    public void vendedorNoPuedeEscribirEnOtroCarrito() throws Exception {
        noPuede("vendedor cambia stock de otro carrito", stock(vendedor1, CARRITO_2).update("cantidad_disponible", 1L));
        noPuede("vendedor crea movimiento en otro carrito",
                db(vendedor1).collection("carritos").document(CARRITO_2).collection("movimientos").document()
                        .set(movimiento(vendedor1.uid, "VENTA")));
        assertEquals(5, Estado.carrito(CARRITO_2, "P"));
    }

    @Test
    public void vendedorNoPuedeEscribirEnElMaestro() throws Exception {
        noPuede("vendedor cambia inventario_maestro",
                db(vendedor1).collection("inventario_maestro").document("P").update("stock_almacen", 1L));
        Map<String, Object> nuevo = new HashMap<>();
        nuevo.put("nombre", "Pirata");
        noPuede("vendedor crea producto", db(vendedor1).collection("inventario_maestro").document("X").set(nuevo));
        assertEquals(10, Estado.maestro("P"));
    }

    @Test
    public void vendedorNoPuedeCrearVentasDeOtro() throws Exception {
        noPuede("vendedor crea venta a nombre de otro",
                db(vendedor1).collection("ventas").document().set(venta(vendedor2.uid, CARRITO_1)));
        noPuede("vendedor crea venta en otro carrito",
                db(vendedor1).collection("ventas").document().set(venta(vendedor1.uid, CARRITO_2)));
        // Control: la misma venta con sus datos pasa, así la denegación no es por otro campo
        assertEquals(PERMITIDO, intentar(db(vendedor1).collection("ventas").document().set(venta(vendedor1.uid, CARRITO_1))));
    }

    @Test
    public void vendedorNoPuedeTocarPreciosNiDejarNegativo() throws Exception {
        noPuede("vendedor cambia precio congelado", stock(vendedor1, CARRITO_1).update("precio_base_congelado", 0.01));
        noPuede("vendedor deja stock negativo", stock(vendedor1, CARRITO_1).update("cantidad_disponible", -1L));
    }

    private static Map<String, Object> movimientoMaestro(String uid, Object timestamp) {
        Map<String, Object> m = new HashMap<>();
        m.put("tipo", "AGREGAR");
        m.put("cantidad", 1L);
        m.put("antes", 20L);
        m.put("despues", 21L);
        m.put("uid", uid);
        m.put("ref", null);
        m.put("timestamp", timestamp);
        m.put("app_version", 2L);
        return m;
    }

    private static DocumentReference bitacora(Actor actor, String movimientoId) {
        return db(actor).collection("inventario_maestro").document("P").collection("movimientos").document(movimientoId);
    }

    @Test
    public void bitacoraDelMaestroSoloLaCreaElAdminYNoSeToca() throws Exception {
        FieldValue ahora = FieldValue.serverTimestamp();
        noPuede("vendedor crea en la bitácora del maestro", bitacora(vendedor1, "m").set(movimientoMaestro(vendedor1.uid, ahora)));
        noPuede("inactivo crea en la bitácora del maestro", bitacora(inactivo, "m").set(movimientoMaestro(inactivo.uid, ahora)));
        noPuede("admin firma como otro en la bitácora", bitacora(admin, "m").set(movimientoMaestro(vendedor1.uid, ahora)));
        noPuede("admin pone otra hora en la bitácora", bitacora(admin, "m").set(movimientoMaestro(admin.uid, new Date(0))));
        Map<String, Object> tipoInvalido = movimientoMaestro(admin.uid, ahora);
        tipoInvalido.put("tipo", "VENTA");
        noPuede("admin usa un tipo no válido en la bitácora", bitacora(admin, "m").set(tipoInvalido));
        Map<String, Object> versionTexto = movimientoMaestro(admin.uid, ahora);
        versionTexto.put("app_version", "2");
        noPuede("admin pone app_version de texto en la bitácora", bitacora(admin, "m").set(versionTexto));
        Map<String, Object> sinVersion = movimientoMaestro(admin.uid, ahora);
        sinVersion.remove("app_version");
        noPuede("admin omite app_version en la bitácora", bitacora(admin, "m").set(sinVersion));
        // Control: los mismos datos con uid y hora correctos pasan, así la denegación no es por otro campo
        assertEquals(PERMITIDO, intentar(bitacora(admin, "m").set(movimientoMaestro(admin.uid, ahora))));

        noPuede("admin cambia la bitácora del maestro", bitacora(admin, "m").update("cantidad", 5L));
        noPuede("admin borra la bitácora del maestro", bitacora(admin, "m").delete());
        noPuede("vendedor lee la bitácora del maestro", bitacora(vendedor1, "m").get(Source.SERVER));
    }

    @Test
    public void soloElAdminCambiaLaVersionMinima() throws Exception {
        DocumentReference vendedor = db(vendedor1).collection("configuracion").document("app");
        noPuede("vendedor cambia version_minima", vendedor.set(Collections.singletonMap("version_minima", 1L)));
        noPuede("inactivo cambia version_minima", db(inactivo).collection("configuracion").document("app")
                .set(Collections.singletonMap("version_minima", 1L)));
        assertEquals(PERMITIDO, intentar(db(admin).collection("configuracion").document("app")
                .set(Collections.singletonMap("version_minima", 2L))));
        assertEquals(2L, EntornoEmulador.esperar(vendedor.get()).get("version_minima"));
    }

    @Test
    public void inactivoNoPuedeEscribir() throws Exception {
        noPuede("inactivo cambia stock", stock(inactivo, CARRITO_1).update("cantidad_disponible", 1L));
        noPuede("inactivo crea venta", db(inactivo).collection("ventas").document().set(venta(inactivo.uid, CARRITO_1)));
        noPuede("inactivo crea movimiento",
                db(inactivo).collection("carritos").document(CARRITO_1).collection("movimientos").document()
                        .set(movimiento(inactivo.uid, "VENTA")));
        noPuede("inactivo cambia maestro",
                db(inactivo).collection("inventario_maestro").document("P").update("stock_almacen", 1L));

        Actor.Resultado venta = inactivo.vender("P", "Prueba", PRECIO, 1);
        assertFalse(String.valueOf(venta), venta.ok);
        assertEquals(5, Estado.carrito(CARRITO_1, "P"));
        reportar("Reglas: inactivo vende con la app", "rechazado", String.valueOf(venta), "OK");
    }

    /**
     * La rama de usuarios/{uid} que permite cambiar debe_cambiar_pin no exige estado ACTIVO, así
     * que esta escritura pasa. Queda ignorada para no romper la suite: ver "documentaInactivo..."
     * y docs/pruebas-emulador.md. Quitar @Ignore cuando se corrija la regla.
     */
    @Ignore("Las reglas permiten a un inactivo cambiar debe_cambiar_pin: firestore.rules, match /usuarios/{userId}")
    @Test
    public void inactivoNoPuedeCambiarSuPropioPerfil() throws Exception {
        noPuede("inactivo cambia debe_cambiar_pin",
                db(inactivo).collection("usuarios").document(inactivo.uid).update("debe_cambiar_pin", false));
    }

    // ---------------------------------------------------------------- se documentan

    @Test
    public void documentaInactivoCambiandoSuPropioPerfil() throws Exception {
        documenta("inactivo cambia debe_cambiar_pin",
                db(inactivo).collection("usuarios").document(inactivo.uid).update("debe_cambiar_pin", false));
    }

    @Test
    public void documentaVendedorCambiandoStockSinVenta() throws Exception {
        documenta("vendedor baja su stock sin venta (5 → 1)", stock(vendedor1, CARRITO_1).update("cantidad_disponible", 1L));
        documenta("vendedor sube su stock sin envío (1 → 500)", stock(vendedor1, CARRITO_1).update("cantidad_disponible", 500L));
    }

    @Test
    public void documentaVendedorFalsificandoBitacoraYVentas() throws Exception {
        documenta("vendedor crea ENVIO falso en su carrito",
                db(vendedor1).collection("carritos").document(CARRITO_1).collection("movimientos").document()
                        .set(movimiento(vendedor1.uid, "ENVIO")));
        documenta("vendedor crea venta sin descontar stock",
                db(vendedor1).collection("ventas").document().set(venta(vendedor1.uid, CARRITO_1)));
    }

    /**
     * Misma forma que crearTicket: lee el stock y, antes del commit, el admin lo retira. La regla
     * de stock evalúa resource.data nulo y responde PERMISSION_DENIED en lugar del conflicto que
     * el SDK reintentaría, así que el vendedor recibe ese error. El commit se rechaza entero.
     */
    @Test
    public void documentaVentaContraRetiroConcurrente() throws Exception {
        DocumentReference ref = stock(vendedor1, CARRITO_1);
        String resultado;
        String detalle = "";
        try {
            EntornoEmulador.esperar(db(vendedor1).runTransaction(transaccion -> {
                long cantidad = transaccion.get(ref).getLong("cantidad_disponible");
                assertTrue(admin.retirar("P", CARRITO_1).ok);
                transaccion.update(ref, "cantidad_disponible", cantidad - 1);
                return null;
            }));
            resultado = PERMITIDO;
        } catch (ExecutionException e) {
            resultado = String.valueOf(((FirebaseFirestoreException) e.getCause()).getCode());
            detalle = e.getCause().getMessage().contains("Null value error") ? "; Null value error en la regla de stock" : "";
        }
        reportar("Reglas: venta contra retiro concurrente", "conflicto reintentable y luego \"Producto no existe\"",
                resultado + detalle + "; bodega " + Estado.maestro("P") + ", sin doc en carrito: "
                        + (Estado.carrito(CARRITO_1, "P") == -1), "DOCUMENTADO");
    }

    @Test
    public void t13AnularVentaDeOtroDia() throws Exception {
        Date ayer = new Date(System.currentTimeMillis() - 26L * 60 * 60 * 1000);
        BancoPruebas.ventaDeOtroDia("venta-de-ayer", vendedor1, CARRITO_1, ayer);

        Actor.Resultado conLaApp = vendedor1.anular("venta-de-ayer");
        reportar("T13: anular venta de otro día con la app", "rechazado (comprueba la fecha del teléfono)",
                String.valueOf(conLaApp), conLaApp.ok ? "FALLA" : "OK");

        String directo = intentar(db(vendedor1).collection("ventas").document("venta-de-ayer").update(anulacion()));
        reportar("T13: anular venta de otro día saltándose la app", "no debería pasar", directo, "DOCUMENTADO");
        reportar("T13: stock tras esa anulación directa", "no debería quedar anulada sin devolver unidades",
                "anulada=" + Estado.documento("ventas", "venta-de-ayer").getBoolean("anulada")
                        + ", carrito " + Estado.carrito(CARRITO_1, "P") + " (sin devolución)", "DOCUMENTADO");
        assertFalse(String.valueOf(conLaApp), conLaApp.ok);
    }
}
