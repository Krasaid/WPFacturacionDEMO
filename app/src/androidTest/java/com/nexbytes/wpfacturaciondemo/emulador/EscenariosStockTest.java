package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_2;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.PRECIO;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.producto;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.reportar;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor2;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.content.Context;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.google.firebase.firestore.DocumentSnapshot;
import com.nexbytes.wpfacturaciondemo.admin.EnvioSinConfirmar;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.Collections;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/**
 * Escenarios deterministas sobre los repositorios reales.
 * Los marcados DOC documentan el comportamiento actual (F5 a F7): solo fallan si la preparación
 * falla, y su resultado se reporta en lugar de afirmarse.
 */
@RunWith(AndroidJUnit4.class)
public class EscenariosStockTest {

    private static final String RAQUETA = "Raqueta Finder";

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void baseLimpia() throws Exception {
        BancoPruebas.reiniciar();
    }

    private static void ok(Actor.Resultado r) {
        assertTrue(String.valueOf(r), r.ok);
    }

    private static void cadenaContinua(String... carritos) throws Exception {
        for (String c : carritos) assertEquals(Collections.emptyList(), Estado.problemasCadena(c));
    }

    private static String cadena(String... carritos) throws Exception {
        for (String c : carritos) {
            if (!Estado.problemasCadena(c).isEmpty()) return "cadena ROTA " + Estado.problemasCadena(c);
        }
        return "cadena continua";
    }

    private static void reportarOk(String id, String esperado, String obtenido) {
        reportar(id, esperado, obtenido, "OK");
    }

    // ---------------------------------------------------------------- venta y anulación

    @Test
    public void ventaNormal() throws Exception {
        producto("P", "Prueba", 20);
        ok(admin.enviar("P", CARRITO_1, 9));
        Actor.Resultado venta = vendedor1.vender("P", "Prueba", PRECIO, 2);
        ok(venta);

        assertEquals(11, Estado.maestro("P"));
        assertEquals(7, Estado.carrito(CARRITO_1, "P"));
        assertFalse(Boolean.TRUE.equals(Estado.documento("ventas", venta.detalle).getBoolean("anulada")));
        cadenaContinua(CARRITO_1);
        reportarOk("Venta normal", "maestro 11, carrito 7", "maestro 11, carrito 7; " + Estado.textoMovimientos(CARRITO_1, "P"));
    }

    @Test
    public void anulacion() throws Exception {
        producto("P", "Prueba", 20);
        ok(admin.enviar("P", CARRITO_1, 9));
        Actor.Resultado venta = vendedor1.vender("P", "Prueba", PRECIO, 2);
        ok(venta);
        ok(vendedor1.anular(venta.detalle));

        assertEquals(9, Estado.carrito(CARRITO_1, "P"));
        assertTrue(Boolean.TRUE.equals(Estado.documento("ventas", venta.detalle).getBoolean("anulada")));
        assertEquals(0, Estado.vendidasNoAnuladas());
        assertFalse(vendedor1.anular(venta.detalle).ok);
        assertEquals(9, Estado.carrito(CARRITO_1, "P"));
        cadenaContinua(CARRITO_1);
        reportarOk("Anulación (y segundo intento rechazado)", "carrito vuelve a 9", "carrito 9; " + Estado.textoMovimientos(CARRITO_1, "P"));
    }

    @Test
    public void anulacionDespuesDeRetirar() throws Exception {
        producto("P", "Prueba", 9);
        ok(admin.enviar("P", CARRITO_1, 5));
        Actor.Resultado venta = vendedor1.vender("P", "Prueba", PRECIO, 2);
        ok(venta);
        ok(admin.retirar("P", CARRITO_1));
        assertEquals(7, Estado.maestro("P"));

        Actor.Resultado delVendedor = vendedor1.anular(venta.detalle);
        assertFalse(delVendedor.ok);
        assertEquals(7, Estado.maestro("P"));

        ok(admin.anular(venta.detalle));
        assertEquals(9, Estado.maestro("P"));
        assertEquals(-1, Estado.carrito(CARRITO_1, "P"));
        cadenaContinua(CARRITO_1);
        reportarOk("Anulación tras retirar", "vendedor rechazado; admin devuelve a bodega: 9",
                "vendedor: " + delVendedor.detalle + "; bodega 9; " + Estado.textoMovimientos(CARRITO_1, "P"));
    }

    // ---------------------------------------------------------------- envío y retiro

    @Test
    public void envioYRetiro() throws Exception {
        producto("P", "Prueba", 10);
        ok(admin.enviar("P", CARRITO_1, 4));
        assertEquals(6, Estado.maestro("P"));
        assertEquals(4, Estado.carrito(CARRITO_1, "P"));
        ok(admin.retirar("P", CARRITO_1));
        assertEquals(10, Estado.maestro("P"));
        assertEquals(-1, Estado.carrito(CARRITO_1, "P"));
        assertFalse(admin.enviar("P", CARRITO_1, 11).ok);
        assertEquals(10, Estado.maestro("P"));
        cadenaContinua(CARRITO_1);
        reportarOk("Envío y retiro", "bodega 10, sin doc en carrito; envío de más rechazado",
                "bodega 10, sin doc; " + Estado.textoMovimientos(CARRITO_1, "P"));
    }

    // ---------------------------------------------------------------- caso raqueta (DOC)

    @Test
    public void raquetaF6RetirarYReenviarUno() throws Exception {
        producto("R", RAQUETA, 9);
        ok(admin.enviar("R", CARRITO_1, 9));
        ok(admin.retirar("R", CARRITO_1));
        ok(admin.enviar("R", CARRITO_1, 1));

        reportar("Raqueta F6: retirar + reenviar 1", "sin error de cálculo; el vendedor pasa de 9 a 1",
                "carrito " + Estado.carrito(CARRITO_1, "R") + ", bodega " + Estado.maestro("R")
                        + "; " + Estado.textoMovimientos(CARRITO_1, "R") + "; " + cadena(CARRITO_1), "DOCUMENTADO");
    }

    @Test
    public void raquetaF7EnvioAlCarritoEquivocado() throws Exception {
        producto("R", RAQUETA, 12);
        ok(admin.enviar("R", CARRITO_1, 9));
        // F7 viene del selector de la pantalla. Aquí se comprueba la consecuencia, no la pantalla.
        ok(admin.enviar("R", CARRITO_2, 3));

        reportar("Raqueta F7: envío al carrito equivocado", "se quería carrito 1 = 12; queda 9 y el carrito 2 recibe 3",
                "carrito 1 = " + Estado.carrito(CARRITO_1, "R") + ", carrito 2 = " + Estado.carrito(CARRITO_2, "R")
                        + ", bodega " + Estado.maestro("R") + "; carrito 2: " + Estado.textoMovimientos(CARRITO_2, "R")
                        + "; " + cadena(CARRITO_1, CARRITO_2), "DOCUMENTADO");
    }

    @Test
    public void raquetaF8ReintentoManualDeEnvio() throws Exception {
        producto("R", RAQUETA, 18);
        ok(admin.enviar("R", CARRITO_1, 9));
        // La bodega queda en 9. El primer commit llegó; el admin no lo supo y repite el mismo envío.
        String envio = admin.nuevoIdEnvio(CARRITO_1);
        ok(admin.enviar(envio, "R", CARRITO_1, 4));
        ok(admin.enviar(envio, "R", CARRITO_1, 4));

        assertEquals(5, Estado.maestro("R"));
        assertEquals(13, Estado.carrito(CARRITO_1, "R"));
        cadenaContinua(CARRITO_1);
        reportarOk("Raqueta F8: reintento manual de envío de 4", "bodega 5, carrito 13",
                "bodega " + Estado.maestro("R") + ", carrito " + Estado.carrito(CARRITO_1, "R")
                        + "; " + Estado.textoMovimientos(CARRITO_1, "R"));
    }

    @Test
    public void reintentoDeEnvioGanaAlControlDeStock() throws Exception {
        producto("R", RAQUETA, 4);
        String envio = admin.nuevoIdEnvio(CARRITO_1);
        ok(admin.enviar(envio, "R", CARRITO_1, 4));
        // La bodega quedó en 0: el reintento debe informar éxito, no "Stock insuficiente"
        ok(admin.enviar(envio, "R", CARRITO_1, 4));

        assertEquals(0, Estado.maestro("R"));
        assertEquals(4, Estado.carrito(CARRITO_1, "R"));
    }

    @Test
    public void dosEnviosDistintosSeSuman() throws Exception {
        producto("R", RAQUETA, 10);
        ok(admin.enviar("R", CARRITO_1, 4));
        ok(admin.enviar("R", CARRITO_1, 4));

        assertEquals(2, Estado.maestro("R"));
        assertEquals(8, Estado.carrito(CARRITO_1, "R"));
        cadenaContinua(CARRITO_1);
    }

    @Test
    public void comprobarEnvioPreguntaAlServidor() throws Exception {
        producto("R", RAQUETA, 10);
        String aplicado = admin.nuevoIdEnvio(CARRITO_1);
        ok(admin.enviar(aplicado, "R", CARRITO_1, 4));

        assertEquals("aplicado", admin.comprobarEnvio(CARRITO_1, aplicado).detalle);
        assertEquals("no aplicado", admin.comprobarEnvio(CARRITO_1, admin.nuevoIdEnvio(CARRITO_1)).detalle);
    }

    @Test
    public void envioSinConfirmarEsPorUsuario() {
        Context contexto = InstrumentationRegistry.getInstrumentation().getTargetContext();
        EnvioSinConfirmar.limpiar(contexto);
        EnvioSinConfirmar.guardar(contexto, "uid-a", "mov-1", CARRITO_1, "Raqueta", 4);

        EnvioSinConfirmar pendiente = EnvioSinConfirmar.obtener(contexto, "uid-a");
        assertEquals("mov-1", pendiente.id);
        assertEquals(CARRITO_1, pendiente.carritoId);
        assertEquals(4, pendiente.cantidad);
        assertNull(EnvioSinConfirmar.obtener(contexto, "uid-b"));

        EnvioSinConfirmar.limpiar(contexto);
        assertNull(EnvioSinConfirmar.obtener(contexto, "uid-a"));
    }

    // ---------------------------------------------------------------- concurrencia

    private static <T> java.util.List<T> aLaVez(java.util.List<Callable<T>> tareas) throws Exception {
        ExecutorService hilos = Executors.newFixedThreadPool(tareas.size());
        CountDownLatch salida = new CountDownLatch(1);
        java.util.List<Future<T>> futuros = new java.util.ArrayList<>();
        for (Callable<T> tarea : tareas) {
            futuros.add(hilos.submit(() -> {
                salida.await();
                return tarea.call();
            }));
        }
        salida.countDown();
        java.util.List<T> resultados = new java.util.ArrayList<>();
        for (Future<T> futuro : futuros) resultados.add(futuro.get());
        hilos.shutdown();
        return resultados;
    }

    @Test
    public void ventaConcurrenteAlEnvioNoBorraElEnvio() throws Exception {
        int rondas = 10;
        for (int i = 0; i < rondas; i++) {
            String sku = "C" + i;
            producto(sku, "Concurrente " + i, 20);
            ok(admin.enviar(sku, CARRITO_1, 2));
            java.util.List<Callable<Actor.Resultado>> tareas = new java.util.ArrayList<>();
            tareas.add(() -> vendedor1.vender(sku, "Concurrente", PRECIO, 1));
            tareas.add(() -> admin.enviar(sku, CARRITO_1, 7));
            for (Actor.Resultado r : aLaVez(tareas)) ok(r);
            assertEquals("Ronda " + i, 8, Estado.carrito(CARRITO_1, sku));
            assertEquals("Ronda " + i, 11, Estado.maestro(sku));
        }
        cadenaContinua(CARRITO_1);
        reportarOk("Venta concurrente al envío (H1), " + rondas + " rondas", "carrito 2 − 1 + 7 = 8 en todas",
                "8 en todas; ningún envío borrado");
    }

    @Test
    public void dosVentasConcurrentesDeDosVendedores() throws Exception {
        BancoPruebas.reiniciar(CARRITO_1);
        int rondas = 5;
        for (int i = 0; i < rondas; i++) {
            String sku = "D" + i;
            producto(sku, "Disputado " + i, 20);
            ok(admin.enviar(sku, CARRITO_1, 5));
            java.util.List<Callable<Actor.Resultado>> tareas = new java.util.ArrayList<>();
            tareas.add(() -> vendedor1.vender(sku, "Disputado", PRECIO, 3));
            tareas.add(() -> vendedor2.vender(sku, "Disputado", PRECIO, 3));
            int exitos = 0;
            for (Actor.Resultado r : aLaVez(tareas)) if (r.ok) exitos++;
            assertEquals("Ronda " + i, 1, exitos);
            assertEquals("Ronda " + i, 2, Estado.carrito(CARRITO_1, sku));
        }
        assertEquals(rondas * 3L, Estado.vendidasNoAnuladas());
        cadenaContinua(CARRITO_1);
        reportarOk("Dos ventas concurrentes de 3 con stock 5, " + rondas + " rondas", "solo una gana; quedan 2; nunca negativo",
                "una ganó en todas; quedan 2");
    }

    // ---------------------------------------------------------------- F1, fusión e IDs

    @Test
    public void agregarProductoConCodigoExistenteEstaBloqueado() throws Exception {
        producto("R", RAQUETA, 9);
        Actor.Resultado intento = admin.crearProducto("R", "Otro nombre", PRECIO, 1);
        assertFalse(intento.ok);
        assertEquals(9, Estado.maestro("R"));
        assertEquals(RAQUETA, Estado.documento("inventario_maestro", "R").getString("nombre"));
        reportarOk("F1: agregar producto con código existente", "rechazado; sigue en 9", "rechazado; bodega 9: " + intento.detalle);
    }

    @Test
    public void fusionConStockEnCarrito() throws Exception {
        producto("A", RAQUETA, 3);
        producto("B", RAQUETA, 7);
        ok(admin.enviar("A", CARRITO_1, 2));
        ok(admin.enviar("B", CARRITO_1, 4));
        ok(admin.fusionar("A", "B"));

        assertEquals(6, Estado.carrito(CARRITO_1, "A"));
        assertEquals(-1, Estado.carrito(CARRITO_1, "B"));
        assertEquals(4, Estado.maestro("A"));
        assertEquals(0, Estado.maestro("B"));
        DocumentSnapshot duplicado = Estado.documento("inventario_maestro", "B");
        assertFalse(Boolean.TRUE.equals(duplicado.getBoolean("activo")));
        assertEquals("A", duplicado.getString("fusionado_en"));
        cadenaContinua(CARRITO_1);
        reportarOk("Fusión con stock en carrito", "carrito 2 + 4 = 6; bodega 1 + 3 = 4; duplicado en 0 e inactivo",
                "carrito 6, bodega 4; " + Estado.textoMovimientos(CARRITO_1, "A"));
    }

    @Test
    public void f5AnulacionDespuesDeFusionar() throws Exception {
        producto("A", RAQUETA, 0);
        producto("B", RAQUETA, 5);
        ok(admin.enviar("B", CARRITO_1, 5));
        Actor.Resultado venta = vendedor1.vender("B", RAQUETA, PRECIO, 2);
        ok(venta);
        ok(admin.fusionar("A", "B"));
        Actor.Resultado delVendedor = vendedor1.anular(venta.detalle);
        Actor.Resultado delAdmin = admin.anular(venta.detalle);

        reportar("F5: anulación después de fusionar", "ideal: las 2 unidades vuelven al producto activo A",
                "vendedor: " + delVendedor + "; admin: " + delAdmin + "; carrito A = " + Estado.carrito(CARRITO_1, "A")
                        + ", bodega A = " + Estado.maestro("A") + ", bodega B inactivo = " + Estado.maestro("B")
                        + "; " + cadena(CARRITO_1), "DOCUMENTADO");
    }

    @Test
    public void productos01Y1NoSeTocanEntreSi() throws Exception {
        producto("01", "Producto cero uno", 5);
        producto("1", "Producto uno", 7);
        ok(admin.enviar("01", CARRITO_1, 3));
        Actor.Resultado venta = vendedor1.vender("01", "Producto cero uno", PRECIO, 1);
        ok(venta);
        ok(vendedor1.anular(venta.detalle));
        assertEquals(7, Estado.maestro("1"));
        assertEquals(-1, Estado.carrito(CARRITO_1, "1"));

        ok(admin.enviar("1", CARRITO_1, 4));
        ok(vendedor1.vender("1", "Producto uno", PRECIO, 2));
        assertEquals(2, Estado.maestro("01"));
        assertEquals(3, Estado.carrito(CARRITO_1, "01"));
        assertEquals(3, Estado.maestro("1"));
        assertEquals(2, Estado.carrito(CARRITO_1, "1"));
        assertNotEquals(Estado.carrito(CARRITO_1, "01"), Estado.carrito(CARRITO_1, "1"));
        cadenaContinua(CARRITO_1);
        reportarOk("Productos 01 y 1", "operar uno no toca el otro", "bodega 2 y 3, carrito 3 y 2");
    }
}
