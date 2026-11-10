package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_2;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.PRECIO;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.reportar;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.Nullable;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario;
import com.nexbytes.wpfacturaciondemo.inventario.CuadreRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.MezclaPaginada;
import com.nexbytes.wpfacturaciondemo.inventario.RegistroBitacora;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Cuadre de inventario contra el emulador, y el filtro de carrito con movimientos de antes de la v2. */
@RunWith(AndroidJUnit4.class)
public class CuadreTest {

    private static final String UNO = "CU1";
    private static final String DOS = "CU2";

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    @Before
    public void base() throws Exception {
        BancoPruebas.reiniciar();
    }

    private static void ok(Actor.Resultado r) {
        assertTrue(String.valueOf(r), r.ok);
    }

    // ---------------------------------------------------------------- 0. filtro de carrito

    /**
     * Movimientos como los de antes de la v2: sin carrito_id ni app_version. El filtro de carrito los
     * lee por ruta (carritos/{c}/movimientos), así que aparecen.
     */
    @Test
    public void filtroDeCarritoMuestraMovimientosSinCarritoId() throws Exception {
        Date ahora = new Date();
        for (int i = 0; i < 3; i++) {
            Map<String, Object> mov = new HashMap<>();
            mov.put("tipo", "VENTA");
            mov.put("producto_id", UNO);
            mov.put("nombre_producto", "Raqueta Vieja");
            mov.put("cantidad", 1L);
            mov.put("antes", 10L - i);
            mov.put("despues", 9L - i);
            mov.put("uid", vendedor1.uid);
            mov.put("nombre", vendedor1.nombre);
            mov.put("ref", "venta-vieja-" + i);
            mov.put("timestamp", new Date(ahora.getTime() - 60_000L * (3 - i)));
            BancoPruebas.crear("carritos/" + CARRITO_1 + "/movimientos", "viejo_" + i, mov);
        }
        BitacoraRepository repo = new BitacoraRepository(admin.firebase.firestore, 50);
        FiltroBitacora filtro = new FiltroBitacora(null, FiltroBitacora.Lugar.CARRITO, CARRITO_1, null, null,
                FiltroBitacora.porDefecto(ahora).desde, null, false);
        List<RegistroBitacora> filas = todas(repo, filtro);
        assertEquals(3, filas.size());
        for (RegistroBitacora r : filas) {
            assertEquals(CARRITO_1, r.getCarritoId());
            assertNull(r.getAppVersion());
            assertNull(r.getCarritoRelacionado());
        }
        reportar("Bitácora: filtro de carrito con movimientos de antes de la v2", "aparecen (se leen por ruta)",
                filas.size() + " movimientos", "OK");
    }

    // ---------------------------------------------------------------- 1. cuadre

    @Test
    public void cuadraEnElCarritoYEnLaBodega() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 6));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 2));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 1));

        CuadreInventario.Fila carrito = fila(cuadrar(CARRITO_1), UNO);
        assertEquals(0, carrito.inicial);
        assertEquals(6, carrito.recibido);
        assertEquals(3, carrito.vendido);
        assertEquals(3, carrito.hay);
        assertEquals(0, carrito.diferencia());
        assertTrue(carrito.tieneReferencia());
        assertEquals(3, carrito.operaciones.size());

        CuadreInventario.Fila bodega = fila(cuadrar(null), UNO);
        assertEquals(0, bodega.inicial);
        assertEquals(20, bodega.recibido);
        assertEquals(6, bodega.retirado);
        assertEquals(14, bodega.hay);
        assertEquals(0, bodega.diferencia());
        reportar("Cuadre: carrito y bodega", "sin diferencias", carrito + " | " + bodega, "OK");
    }

    @Test
    public void bajaSinVentaNiMovimientoEsDiferenciaEnElProductoYCarritoCorrectos() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.crearProducto(DOS, "Raqueta Dos", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 6));
        ok(admin.enviar(DOS, CARRITO_1, 4));
        ok(admin.enviar(UNO, CARRITO_2, 5));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 1));
        BancoPruebas.cambiarSinMovimiento("carritos/" + CARRITO_1 + "/stock/" + UNO, "cantidad_disponible", 2);

        CuadreRepository.Resultado c1 = cuadrar(CARRITO_1);
        CuadreInventario.Fila uno = fila(c1, UNO);
        assertTrue(uno.tieneDiferencia());
        assertEquals(5, uno.deberia);
        assertEquals(2, uno.hay);
        assertEquals(-3, uno.diferencia());
        assertFalse(fila(c1, DOS).tieneDiferencia());
        assertEquals(1, c1.conDiferencia());
        assertEquals(UNO, c1.filas.get(0).productoId);
        assertEquals(0, cuadrar(CARRITO_2).conDiferencia());
        assertEquals(0, cuadrar(null).conDiferencia());
        reportar("Cuadre: baja sin registro", "solo " + UNO + " en " + CARRITO_1 + ", −3", String.valueOf(uno), "OK");
    }

    @Test
    public void ventasAnuladasNoCuentanComoVendidas() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 6));
        Actor.Resultado venta = vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 3);
        ok(venta);
        ok(vendedor1.anular(venta.detalle));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 1));

        CuadreInventario.Fila f = fila(cuadrar(CARRITO_1), UNO);
        assertEquals(1, f.vendido);
        assertEquals(0, f.anulado);
        assertEquals(5, f.hay);
        assertEquals(0, f.diferencia());
        int anuladas = 0;
        for (CuadreInventario.Evento e : f.operaciones) if (e.anulada) anuladas++;
        assertEquals(1, anuladas);

        // Anulación de un producto ya retirado: las unidades vuelven a la bodega, no al carrito
        Actor.Resultado otra = vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 2);
        ok(otra);
        ok(admin.retirar(UNO, CARRITO_1));
        ok(admin.anular(otra.detalle));
        CuadreInventario.Fila carrito = fila(cuadrar(CARRITO_1), UNO);
        assertEquals(0, carrito.diferencia());
        assertEquals(3, carrito.vendido);
        assertEquals(0, carrito.hay);
        CuadreInventario.Fila bodega = fila(cuadrar(null), UNO);
        assertEquals(0, bodega.diferencia());
        assertEquals(2, bodega.anulado);
        reportar("Cuadre: ventas anuladas", "no cuentan como vendidas", carrito + " | " + bodega, "OK");
    }

    @Test
    public void productosFusionadosSeSumanAlQueSeQueda() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.crearProducto(DOS, "Raqueta Dos", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 5));
        ok(admin.enviar(DOS, CARRITO_1, 4));
        ok(vendedor1.vender(DOS, "Raqueta Dos", PRECIO, 1));
        ok(admin.fusionar(UNO, DOS));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 2));

        CuadreRepository.Resultado r = cuadrar(CARRITO_1);
        assertEquals(String.valueOf(r.filas), 1, r.filas.size());
        CuadreInventario.Fila f = r.filas.get(0);
        assertEquals(UNO, f.productoId);
        assertTrue(f.fusionados.contains(DOS));
        assertEquals(9, f.recibido);
        assertEquals(3, f.vendido);
        assertEquals(6, f.hay);
        assertEquals(0, f.diferencia());
        CuadreRepository.Resultado bodega = cuadrar(null);
        assertEquals(String.valueOf(bodega.filas), 1, bodega.filas.size());
        assertEquals(0, bodega.filas.get(0).diferencia());
        reportar("Cuadre: fusionados", "se suman al que se queda", String.valueOf(f), "OK");
    }

    // ---------------------------------------------------------------- apoyo

    /** Cuadre de hoy (desde las 00:00) como el admin; también lo usa InvarianteStockTest. */
    // ---------------------------------------------------------------- 2. aviso de versión antigua

    /** Una venta sin movimiento VENTA (como las de antes de la v2) enciende el aviso; solo en ese carrito. */
    @Test
    public void ventaSinMovimientoAvisaVersionAntigua() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 6));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 1));
        assertEquals(0, cuadrar(CARRITO_1).ventasSinMovimiento);

        Map<String, Object> venta = new HashMap<>();
        venta.put("carrito_id", CARRITO_1);
        venta.put("vendedor_id", vendedor1.uid);
        venta.put("vendedor_nombre", vendedor1.nombre);
        venta.put("fecha", com.nexbytes.wpfacturaciondemo.util.FechaUtils.fechaHoyISO());
        venta.put("timestamp", new Date());
        venta.put("total", PRECIO);
        venta.put("anulada", false);
        BancoPruebas.crear("ventas", "venta-sin-movimiento", venta);

        CuadreRepository.Resultado r = cuadrar(CARRITO_1);
        assertEquals(1, r.ventasSinMovimiento);
        assertEquals(0, cuadrar(CARRITO_2).ventasSinMovimiento);
        assertEquals(0, cuadrar(null).ventasSinMovimiento);
        reportar("Cuadre: venta sin movimiento", "aviso de versión antigua solo en " + CARRITO_1,
                r.ventasSinMovimiento + " venta(s)", "OK");
    }

    static CuadreRepository.Resultado cuadrar(@Nullable String carritoId) throws Exception {
        EntornoEmulador.exigir(admin.firebase);
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<CuadreRepository.Resultado> salida = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        new CuadreRepository(admin.firebase.firestore).cuadrar(carritoId, FiltroBitacora.inicioDelDia(new Date(), 0),
                null, Runnable::run, new CuadreRepository.Callback() {
                    @Override public void onAvance(String paso) {}
                    @Override public void onTerminado(CuadreRepository.Resultado r) {
                        salida.set(r);
                        listo.countDown();
                    }
                    @Override public void onError(Exception e) {
                        error.set(e);
                        listo.countDown();
                    }
                });
        assertTrue("El cuadre no terminó", listo.await(120, TimeUnit.SECONDS));
        if (error.get() != null) throw error.get();
        return salida.get();
    }

    private static CuadreInventario.Fila fila(CuadreRepository.Resultado r, String sku) {
        for (CuadreInventario.Fila f : r.filas) if (sku.equals(f.productoId)) return f;
        throw new AssertionError("Sin fila para " + sku + ": " + r.filas);
    }

    private static List<RegistroBitacora> todas(BitacoraRepository repo, FiltroBitacora filtro) throws Exception {
        BitacoraRepository.Consulta consulta = repo.consultar(filtro);
        List<RegistroBitacora> filas = new ArrayList<>();
        do {
            CountDownLatch listo = new CountDownLatch(1);
            AtomicReference<Exception> error = new AtomicReference<>();
            consulta.siguiente(new MezclaPaginada.Respuesta<RegistroBitacora>() {
                @Override public void onPagina(List<RegistroBitacora> elementos, boolean hayMas) {
                    filas.addAll(elementos);
                    listo.countDown();
                }
                @Override public void onError(Exception e) {
                    error.set(e);
                    listo.countDown();
                }
            });
            assertTrue(listo.await(60, TimeUnit.SECONDS));
            if (error.get() != null) throw error.get();
        } while (consulta.hayMas());
        return filas;
    }
}
