package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.PRECIO;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.producto;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.nexbytes.wpfacturaciondemo.BuildConfig;
import com.nexbytes.wpfacturaciondemo.inventario.MovimientoMaestro;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

/** Cada escritura de stock_almacen (M1 a M8 de la auditoría) deja su movimiento en la bodega. */
@RunWith(AndroidJUnit4.class)
public class BitacoraMaestroTest {

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
    }

    private static Estado.Movimiento unico(String sku) throws Exception {
        List<Estado.Movimiento> movimientos = Estado.movimientosMaestro(sku);
        assertEquals(movimientos.toString(), 1, movimientos.size());
        return movimientos.get(0);
    }

    private static Estado.Movimiento ultimo(String sku) throws Exception {
        List<Estado.Movimiento> movimientos = Estado.movimientosMaestro(sku);
        return movimientos.get(movimientos.size() - 1);
    }

    private static void comprobar(Estado.Movimiento m, String tipo, long cantidad, long antes, long despues) {
        assertEquals(tipo, m.tipo);
        assertEquals(cantidad, m.cantidad);
        assertEquals(antes, m.antes);
        assertEquals(despues, m.despues);
        assertEquals(admin.uid, m.uid);
        assertEquals(Long.valueOf(BuildConfig.VERSION_CODE), m.appVersion);
        assertNotNull(m.fecha);
    }

    @Test
    public void m1CrearProducto() throws Exception {
        assertTrue(admin.crearProducto("N", "Nuevo", PRECIO, 7).ok);

        Estado.Movimiento m = unico("N");
        comprobar(m, MovimientoMaestro.CREACION, 7, 0, 7);
        assertEquals(MovimientoMaestro.ID_CREACION, m.id);
        assertNull(m.ref);
    }

    @Test
    public void m2ReactivarYAgregar() throws Exception {
        producto("P", "Prueba", 0);
        assertTrue(admin.eliminar("P").ok);
        assertTrue(admin.reactivarYAgregar("P", 3).ok);

        Estado.Movimiento m = unico("P");
        comprobar(m, MovimientoMaestro.REACTIVACION, 3, 0, 3);
        assertEquals(Estado.documento("inventario_maestro", "P").getString("reactivacion_id"), m.ref);
    }

    @Test
    public void m3AgregarStock() throws Exception {
        producto("P", "Prueba", 5);
        assertTrue(admin.agregarStock("P", 4).ok);

        comprobar(unico("P"), MovimientoMaestro.AGREGAR, 4, 5, 9);
        assertEquals(9, Estado.maestro("P"));
    }

    @Test
    public void m3AProductoInexistenteNoCreaNada() throws Exception {
        assertFalse(admin.agregarStock("NO", 4).ok);
        assertTrue(Estado.movimientosMaestro("NO").isEmpty());
    }

    @Test
    public void m3ConcurrenteNoPierdeSumas() throws Exception {
        producto("P", "Prueba", 0);
        ExecutorService pool = Executors.newFixedThreadPool(4);
        List<Callable<Actor.Resultado>> tareas = new ArrayList<>();
        for (int i = 0; i < 8; i++) tareas.add(() -> admin.agregarStock("P", 1));
        try {
            for (Future<Actor.Resultado> r : pool.invokeAll(tareas)) assertTrue(String.valueOf(r.get()), r.get().ok);
        } finally {
            pool.shutdown();
        }

        assertEquals(8, Estado.maestro("P"));
        List<String> problemas = Estado.problemasCadenaMaestro("P", 0, 8);
        assertTrue(problemas.toString(), problemas.isEmpty());
    }

    @Test
    public void m4Envio() throws Exception {
        producto("P", "Prueba", 10);
        assertTrue(admin.enviar("P", CARRITO_1, 3).ok);

        Estado.Movimiento m = unico("P");
        comprobar(m, MovimientoMaestro.ENVIO, 3, 10, 7);
        assertEquals(CARRITO_1, m.carritoId);
        assertEquals(Estado.movimientos(CARRITO_1).get(0).id, m.ref);
    }

    @Test
    public void m5Retiro() throws Exception {
        producto("P", "Prueba", 10);
        assertTrue(admin.enviar("P", CARRITO_1, 3).ok);
        assertTrue(admin.retirar("P", CARRITO_1).ok);

        Estado.Movimiento m = ultimo("P");
        comprobar(m, MovimientoMaestro.RETIRO, 3, 7, 10);
        assertEquals(CARRITO_1, m.carritoId);
        assertEquals(Estado.movimientos(CARRITO_1).get(1).id, m.ref);
    }

    @Test
    public void m5RetiroSinUnidadesNoTocaLaBodega() throws Exception {
        producto("P", "Prueba", 2);
        assertTrue(admin.enviar("P", CARRITO_1, 2).ok);
        vendedor1.usarCarrito(CARRITO_1);
        assertTrue(vendedor1.vender("P", "Prueba", PRECIO, 2).ok);
        assertTrue(admin.retirar("P", CARRITO_1).ok);

        assertEquals(1, Estado.movimientosMaestro("P").size());
        assertEquals(0, Estado.maestro("P"));
    }

    @Test
    public void m6AnulacionALaBodegaConservaElMovimientoDelCarrito() throws Exception {
        producto("P", "Prueba", 10);
        assertTrue(admin.enviar("P", CARRITO_1, 5).ok);
        vendedor1.usarCarrito(CARRITO_1);
        Actor.Resultado venta = vendedor1.vender("P", "Prueba", PRECIO, 2);
        assertTrue(venta.ok);
        assertTrue(admin.retirar("P", CARRITO_1).ok);
        admin.usarCarrito(null);
        assertTrue(admin.anular(venta.detalle).ok);

        // El retiro devolvió 3: 5 + 3 = 8, y la anulación suma las 2 vendidas
        Estado.Movimiento m = ultimo("P");
        comprobar(m, MovimientoMaestro.ANULACION, 2, 8, 10);
        assertEquals(venta.detalle, m.ref);
        assertEquals(CARRITO_1, m.carritoId);
        assertEquals(venta.detalle + "_anulacion_000", m.id);

        List<Estado.Movimiento> carrito = Estado.movimientos(CARRITO_1);
        Estado.Movimiento delCarrito = carrito.get(carrito.size() - 1);
        assertEquals("ANULACION", delCarrito.tipo);
        assertTrue(delCarrito.alAlmacen);
        assertEquals(8, delCarrito.antes);
        assertEquals(10, delCarrito.despues);
        assertEquals(m.id, delCarrito.id);
    }

    @Test
    public void anulacionAlCarritoNoTocaLaBodega() throws Exception {
        producto("P", "Prueba", 10);
        assertTrue(admin.enviar("P", CARRITO_1, 5).ok);
        vendedor1.usarCarrito(CARRITO_1);
        Actor.Resultado venta = vendedor1.vender("P", "Prueba", PRECIO, 2);
        assertTrue(vendedor1.anular(venta.detalle).ok);

        assertEquals(1, Estado.movimientosMaestro("P").size());
    }

    @Test
    public void m7YM8FusionMueveLaBodegaYDejaAmbosMovimientos() throws Exception {
        producto("A", "Raqueta", 10);
        producto("B", "Raquetas", 4);
        assertTrue(admin.fusionar("A", "B").ok);

        Estado.Movimiento entrada = unico("A");
        Estado.Movimiento salida = unico("B");
        comprobar(entrada, MovimientoMaestro.FUSION_ENTRADA, 4, 10, 14);
        comprobar(salida, MovimientoMaestro.FUSION_SALIDA, 4, 4, 0);
        String fusionId = Estado.documento("inventario_maestro", "B").getString("fusion_id");
        assertEquals(fusionId, entrada.ref);
        assertEquals(fusionId, salida.ref);
    }

    @Test
    public void fusionSinUnidadesEnBodegaNoDejaMovimiento() throws Exception {
        producto("A", "Raqueta", 10);
        producto("B", "Raquetas", 0);
        assertTrue(admin.fusionar("A", "B").ok);

        assertTrue(Estado.movimientosMaestro("A").isEmpty());
        assertTrue(Estado.movimientosMaestro("B").isEmpty());
    }

    @Test
    public void todosLosMovimientosDeCarritoLlevanVersion() throws Exception {
        producto("A", "Raqueta", 10);
        producto("B", "Raquetas", 10);
        producto("C", "Pelota", 0);
        assertTrue(admin.enviar("A", CARRITO_1, 5).ok);
        assertTrue(admin.enviar("B", CARRITO_1, 5).ok);
        assertTrue(admin.enviar("C", CARRITO_1, 0).ok);
        vendedor1.usarCarrito(CARRITO_1);
        Actor.Resultado venta = vendedor1.vender("A", "Raqueta", PRECIO, 1);
        assertTrue(vendedor1.anular(venta.detalle).ok);
        assertTrue(admin.fusionar("A", "B").ok);
        assertTrue(admin.eliminar("C").ok);
        assertTrue(admin.retirar("A", CARRITO_1).ok);

        Set<String> tipos = new HashSet<>();
        for (Estado.Movimiento m : Estado.movimientos(CARRITO_1)) {
            assertEquals(m.toString(), Long.valueOf(BuildConfig.VERSION_CODE), m.appVersion);
            tipos.add(m.tipo);
        }
        assertEquals(Set.of("ENVIO", "VENTA", "ANULACION", "FUSION", "RETIRO"), tipos);
    }

    @Test
    public void laCadenaCuadraTrasUnaSecuenciaCompleta() throws Exception {
        producto("A", "Raqueta", 10);
        assertTrue(admin.agregarStock("A", 5).ok);
        assertTrue(admin.enviar("A", CARRITO_1, 6).ok);
        assertTrue(admin.retirar("A", CARRITO_1).ok);
        assertTrue(admin.agregarStock("A", 1).ok);

        List<String> problemas = Estado.problemasCadenaMaestro("A", 10, Estado.maestro("A"));
        assertTrue(problemas.toString(), problemas.isEmpty());
        assertEquals(16, Estado.maestro("A"));
    }
}
