package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_2;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.PRECIO;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.reportar;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor2;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import androidx.annotation.Nullable;

import com.nexbytes.wpfacturaciondemo.BuildConfig;
import androidx.test.ext.junit.runners.AndroidJUnit4;

import com.nexbytes.wpfacturaciondemo.inventario.BitacoraRepository;
import com.nexbytes.wpfacturaciondemo.inventario.FiltroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.MezclaPaginada;
import com.nexbytes.wpfacturaciondemo.inventario.RegistroBitacora;
import com.nexbytes.wpfacturaciondemo.inventario.VerificadorBitacora;

import org.junit.Before;
import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Panel de bitácora: la lista junta bodega y carritos, los filtros, la paginación y "Verificar". */
@RunWith(AndroidJUnit4.class)
public class BitacoraTest {

    private static final String UNO = "BT1";
    private static final String DOS = "BT2";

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

    // ---------------------------------------------------------------- lista

    @Test
    public void listaCombinaBodegaYCarritosDelMasRecienteAlMasAntiguo() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Bitácora", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 5));
        ok(vendedor1.vender(UNO, "Raqueta Bitácora", PRECIO, 2));
        ok(admin.agregarStock(UNO, 4));

        List<RegistroBitacora> filas = todas(repo(50), FiltroBitacora.porDefecto(new Date()));
        assertEquals(textos(filas), 5, filas.size());
        assertEquals("bodega AGREGAR", texto(filas.get(0)));
        assertEquals(CARRITO_1 + " VENTA", texto(filas.get(1)));
        // El envío escribe los dos movimientos en la misma transacción: misma hora
        Set<String> envio = new HashSet<>();
        envio.add(texto(filas.get(2)));
        envio.add(texto(filas.get(3)));
        assertTrue(envio.contains("bodega ENVIO") && envio.contains(CARRITO_1 + " ENVIO"));
        assertEquals("bodega CREACION", texto(filas.get(4)));
        for (int i = 1; i < filas.size(); i++) {
            assertFalse(filas.get(i).getFecha().after(filas.get(i - 1).getFecha()));
        }
        assertEquals(-2, filas.get(1).variacion());
        for (RegistroBitacora r : filas) {
            assertEquals(Long.valueOf(BuildConfig.VERSION_CODE), r.getAppVersion());
            assertEquals(BuildConfig.VERSION_NAME, r.getAppVersionName());
        }
        assertEquals(UNO, filas.get(0).getProductoId());

        BitacoraRepository.Catalogos c = catalogos();
        assertEquals("Vendedor Uno", c.nombreUsuario(filas.get(1)));
        assertEquals("Admin Prueba", c.nombreUsuario(filas.get(0)));
        assertEquals("Carrito Uno", c.nombreCarrito(filas.get(1).getCarritoId()));
        reportar("Bitácora: lista combinada", "bodega y carrito en orden", textos(filas), "OK");
    }

    @Test
    public void filtrosYPaginacion() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.crearProducto(DOS, "Raqueta Dos", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 6));
        ok(admin.enviar(DOS, CARRITO_2, 3));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 5));
        ok(vendedor2.vender(DOS, "Raqueta Dos", PRECIO, 1));
        BitacoraRepository repo = repo(50);
        Date hoy = new Date();
        Date desde = FiltroBitacora.porDefecto(hoy).desde;

        List<RegistroBitacora> todas = todas(repo, FiltroBitacora.porDefecto(hoy));
        assertEquals(textos(todas), 8, todas.size());

        List<RegistroBitacora> producto = todas(repo, filtro(UNO, FiltroBitacora.Lugar.TODOS, null, null, null, desde, null, false));
        assertEquals(textos(producto), 4, producto.size());
        for (RegistroBitacora r : producto) assertEquals(UNO, r.getProductoId());

        List<RegistroBitacora> bodega = todas(repo, filtro(null, FiltroBitacora.Lugar.BODEGA, null, null, null, desde, null, false));
        assertEquals(textos(bodega), 4, bodega.size());
        for (RegistroBitacora r : bodega) assertTrue(r.esBodega());

        List<RegistroBitacora> carrito2 = todas(repo, filtro(null, FiltroBitacora.Lugar.CARRITO, CARRITO_2, null, null, desde, null, false));
        assertEquals(textos(carrito2), 2, carrito2.size());
        for (RegistroBitacora r : carrito2) assertEquals(CARRITO_2, r.getCarritoId());

        List<RegistroBitacora> productoEnCarrito = todas(repo, filtro(UNO, FiltroBitacora.Lugar.CARRITO, CARRITO_1, null, null, desde, null, false));
        assertEquals(textos(productoEnCarrito), 2, productoEnCarrito.size());

        List<RegistroBitacora> usuario = todas(repo, filtro(null, FiltroBitacora.Lugar.TODOS, null, vendedor1.uid, null, desde, null, false));
        assertEquals(textos(usuario), 1, usuario.size());
        assertEquals(CARRITO_1 + " VENTA", texto(usuario.get(0)));

        List<RegistroBitacora> ventas = todas(repo, filtro(null, FiltroBitacora.Lugar.TODOS, null, null, FiltroBitacora.Tipo.VENTA, desde, null, false));
        assertEquals(textos(ventas), 2, ventas.size());

        List<RegistroBitacora> enviosBodega = todas(repo, filtro(null, FiltroBitacora.Lugar.BODEGA, null, null, FiltroBitacora.Tipo.ENVIO, desde, null, false));
        assertEquals(textos(enviosBodega), 2, enviosBodega.size());

        // Bajas de 5 o más: la venta de 5 y el envío de 6 desde la bodega
        List<RegistroBitacora> bajas = todas(repo, FiltroBitacora.porDefecto(hoy).conBajasGrandes(true));
        assertEquals(textos(bajas), 2, bajas.size());

        assertTrue(todas(repo, filtro(null, FiltroBitacora.Lugar.TODOS, null, null, null,
                FiltroBitacora.inicioDelDia(hoy, 1), null, false)).isEmpty());
        assertTrue(todas(repo, filtro(null, FiltroBitacora.Lugar.TODOS, null, null, null,
                desde, FiltroBitacora.inicioDelDia(hoy, 0), false)).isEmpty());

        // De a 3: las mismas 8, en orden y sin repetir
        BitacoraRepository.Consulta consulta = repo(3).consultar(FiltroBitacora.porDefecto(hoy));
        Pagina primera = pagina(consulta);
        assertEquals(3, primera.filas.size());
        assertTrue(primera.hayMas);
        List<RegistroBitacora> paginadas = new ArrayList<>(primera.filas);
        while (consulta.hayMas()) paginadas.addAll(pagina(consulta).filas);
        assertEquals(textos(todas), textos(paginadas));
        reportar("Bitácora: filtros", "producto, lugar, usuario, tipo, fechas, bajas, páginas de 3",
                "todas " + todas.size() + ", producto " + producto.size() + ", bodega " + bodega.size()
                        + ", bajas " + bajas.size(), "OK");
    }

    // ---------------------------------------------------------------- verificar

    @Test
    public void verificarDetectaCambiosSinMovimientoEnBodegaYCarrito() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 5));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 1));
        Resultado limpio = verificar();
        assertTrue(String.valueOf(limpio.hallazgos), limpio.hallazgos.isEmpty());

        // Producto de antes de la bitácora: stock sin ningún movimiento
        BancoPruebas.producto("PREVIO", "Raqueta Previa", 7);
        // Cambios sin movimiento, como una edición a mano en la consola
        BancoPruebas.cambiarSinMovimiento("inventario_maestro/" + UNO, "stock_almacen", 99);
        BancoPruebas.cambiarSinMovimiento("carritos/" + CARRITO_1 + "/stock/" + UNO, "cantidad_disponible", 50);
        // Después de los saltos la app sigue registrando: el salto queda entre dos movimientos
        ok(admin.agregarStock(UNO, 1));
        ok(vendedor1.vender(UNO, "Raqueta Uno", PRECIO, 1));

        Resultado r = verificar();
        VerificadorBitacora.Hallazgo enBodega = buscar(r.hallazgos, null, UNO);
        VerificadorBitacora.Hallazgo enCarrito = buscar(r.hallazgos, CARRITO_1, UNO);
        VerificadorBitacora.Hallazgo previo = buscar(r.hallazgos, null, "PREVIO");
        assertEquals(String.valueOf(r.hallazgos), 3, r.hallazgos.size());

        assertEquals(VerificadorBitacora.Hallazgo.Tipo.SIN_REGISTRO, enBodega.tipo);
        assertEquals(15, enBodega.esperado);
        assertEquals(99, enBodega.actual);
        assertEquals("ENVIO", enBodega.previo.getTipo());
        assertEquals("AGREGAR", enBodega.siguiente.getTipo());

        assertEquals(VerificadorBitacora.Hallazgo.Tipo.SIN_REGISTRO, enCarrito.tipo);
        assertEquals(4, enCarrito.esperado);
        assertEquals(50, enCarrito.actual);
        assertEquals("VENTA", enCarrito.previo.getTipo());
        assertEquals("VENTA", enCarrito.siguiente.getTipo());

        assertEquals(VerificadorBitacora.Hallazgo.Tipo.INICIO_DEL_REGISTRO, previo.tipo);
        assertEquals(7, previo.actual);
        reportar("Bitácora: Verificar", "salto en bodega y en carrito; inicio del registro",
                enBodega + " | " + enCarrito + " | " + previo, "OK");
    }

    @Test
    public void verificarUnProductoSoloMiraEseProducto() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.crearProducto(DOS, "Raqueta Dos", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 5));
        ok(admin.enviar(DOS, CARRITO_1, 3));
        ok(admin.enviar(DOS, CARRITO_2, 2));
        ok(vendedor1.vender(DOS, "Raqueta Dos", PRECIO, 1));
        assertTrue(verificarProducto(UNO).hallazgos.isEmpty());
        assertTrue(verificarProducto(DOS).hallazgos.isEmpty());

        // Fusión: DOS se une en UNO; DOS queda en 0 en el carrito 1 sin movimiento propio
        ok(admin.fusionar(UNO, DOS));
        Resultado uno = verificarProducto(UNO);
        Resultado dos = verificarProducto(DOS);
        assertTrue(String.valueOf(uno.hallazgos), uno.hallazgos.isEmpty());
        assertTrue(String.valueOf(dos.hallazgos), dos.hallazgos.isEmpty());

        BancoPruebas.cambiarSinMovimiento("carritos/" + CARRITO_2 + "/stock/" + UNO, "cantidad_disponible", 9);
        BancoPruebas.cambiarSinMovimiento("inventario_maestro/" + DOS, "stock_almacen", 4);
        Resultado conSalto = verificarProducto(UNO);
        assertEquals(String.valueOf(conSalto.hallazgos), 1, conSalto.hallazgos.size());
        VerificadorBitacora.Hallazgo h = buscar(conSalto.hallazgos, CARRITO_2, UNO);
        assertTrue(h.esError());
        assertEquals(2, h.esperado);
        assertEquals(9, h.actual);
        // El salto de DOS en la bodega no aparece al revisar UNO, y sí al revisar DOS
        VerificadorBitacora.Hallazgo bodegaDos = buscar(verificarProducto(DOS).hallazgos, null, DOS);
        assertEquals(0, bodegaDos.esperado);
        assertEquals(4, bodegaDos.actual);
        // Lugares: la bodega y los dos carritos
        assertEquals(3, conSalto.lugares);
        reportar("Bitácora: Verificar un producto", "solo ese producto, con fusión, sin falsos positivos",
                h + " | " + bodegaDos, "OK");
    }

    @Test
    public void contraparteDeUnEnvio() throws Exception {
        ok(admin.crearProducto(UNO, "Raqueta Uno", PRECIO, 20));
        ok(admin.enviar(UNO, CARRITO_1, 5));
        BitacoraRepository repo = repo(50);
        RegistroBitacora enCarrito = null;
        for (RegistroBitacora r : todas(repo, FiltroBitacora.porDefecto(new Date()))) {
            if (!r.esBodega() && "ENVIO".equals(r.getTipo())) enCarrito = r;
        }
        assertNotNull(enCarrito);
        RegistroBitacora enBodega = contraparte(repo, enCarrito);
        assertNotNull(enBodega);
        assertTrue(enBodega.esBodega());
        assertEquals(-5, enBodega.variacion());
        assertEquals(CARRITO_1, enBodega.carritoDeLaContraparte());
        RegistroBitacora deVuelta = contraparte(repo, enBodega);
        assertEquals(enCarrito.getId(), deVuelta.getId());
        assertEquals(5, deVuelta.variacion());
    }

    // ---------------------------------------------------------------- apoyo

    static final class Resultado {
        final List<VerificadorBitacora.Hallazgo> hallazgos;
        final int lugares;
        Resultado(List<VerificadorBitacora.Hallazgo> hallazgos, int lugares) {
            this.hallazgos = hallazgos;
            this.lugares = lugares;
        }
    }

    /** Verificar como el admin; también lo usa InvarianteStockTest. */
    static Resultado verificar() throws Exception {
        EntornoEmulador.exigir(admin.firebase);
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<Resultado> salida = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        new BitacoraRepository(admin.firebase.firestore, 50).verificar(Runnable::run,
                new BitacoraRepository.VerificacionCallback() {
                    @Override public void onAvance(String paso, @Nullable String nombre, int hechos, int total) {}
                    @Override public void onTerminado(List<VerificadorBitacora.Hallazgo> hallazgos, int lugares) {
                        salida.set(new Resultado(hallazgos, lugares));
                        listo.countDown();
                    }
                    @Override public void onError(Exception e) {
                        error.set(e);
                        listo.countDown();
                    }
                });
        assertTrue("Verificar no terminó", listo.await(120, TimeUnit.SECONDS));
        if (error.get() != null) throw error.get();
        return salida.get();
    }

    static Resultado verificarProducto(String sku) throws Exception {
        EntornoEmulador.exigir(admin.firebase);
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<Resultado> salida = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        new BitacoraRepository(admin.firebase.firestore, 50).verificarProducto(sku, Runnable::run,
                new BitacoraRepository.VerificacionCallback() {
                    @Override public void onAvance(String paso, @Nullable String nombre, int hechos, int total) {}
                    @Override public void onTerminado(List<VerificadorBitacora.Hallazgo> hallazgos, int lugares) {
                        salida.set(new Resultado(hallazgos, lugares));
                        listo.countDown();
                    }
                    @Override public void onError(Exception e) {
                        error.set(e);
                        listo.countDown();
                    }
                });
        assertTrue("Verificar el producto no terminó", listo.await(60, TimeUnit.SECONDS));
        if (error.get() != null) throw error.get();
        return salida.get();
    }

    private static BitacoraRepository repo(int pagina) {
        EntornoEmulador.exigir(admin.firebase);
        return new BitacoraRepository(admin.firebase.firestore, pagina);
    }

    private static FiltroBitacora filtro(String sku, FiltroBitacora.Lugar lugar, String carrito, String uid,
                                         FiltroBitacora.Tipo tipo, Date desde, Date hasta, boolean bajas) {
        return new FiltroBitacora(sku, lugar, carrito, uid, tipo, desde, hasta, bajas);
    }

    private static final class Pagina {
        final List<RegistroBitacora> filas;
        final boolean hayMas;
        Pagina(List<RegistroBitacora> filas, boolean hayMas) {
            this.filas = filas;
            this.hayMas = hayMas;
        }
    }

    private static Pagina pagina(BitacoraRepository.Consulta consulta) throws Exception {
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<Pagina> salida = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        consulta.siguiente(new MezclaPaginada.Respuesta<RegistroBitacora>() {
            @Override public void onPagina(List<RegistroBitacora> elementos, boolean hayMas) {
                salida.set(new Pagina(elementos, hayMas));
                listo.countDown();
            }
            @Override public void onError(Exception e) {
                error.set(e);
                listo.countDown();
            }
        });
        assertTrue("La página no llegó", listo.await(60, TimeUnit.SECONDS));
        if (error.get() != null) throw error.get();
        return salida.get();
    }

    private static List<RegistroBitacora> todas(BitacoraRepository repo, FiltroBitacora filtro) throws Exception {
        BitacoraRepository.Consulta consulta = repo.consultar(filtro);
        List<RegistroBitacora> filas = new ArrayList<>();
        do {
            filas.addAll(pagina(consulta).filas);
        } while (consulta.hayMas());
        return filas;
    }

    private static RegistroBitacora contraparte(BitacoraRepository repo, RegistroBitacora r) throws Exception {
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<RegistroBitacora> salida = new AtomicReference<>();
        AtomicReference<Exception> error = new AtomicReference<>();
        repo.contraparte(r, new BitacoraRepository.ContraparteCallback() {
            @Override public void onResultado(@Nullable RegistroBitacora otro) {
                salida.set(otro);
                listo.countDown();
            }
            @Override public void onError(Exception e) {
                error.set(e);
                listo.countDown();
            }
        });
        assertTrue(listo.await(60, TimeUnit.SECONDS));
        if (error.get() != null) throw error.get();
        return salida.get();
    }

    private static BitacoraRepository.Catalogos catalogos() throws Exception {
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<BitacoraRepository.Catalogos> salida = new AtomicReference<>();
        repo(50).cargarCatalogos(new BitacoraRepository.CatalogosCallback() {
            @Override public void onExito(BitacoraRepository.Catalogos c) {
                salida.set(c);
                listo.countDown();
            }
            @Override public void onError(Exception e) { listo.countDown(); }
        });
        assertTrue(listo.await(60, TimeUnit.SECONDS));
        assertNotNull(salida.get());
        return salida.get();
    }

    private static VerificadorBitacora.Hallazgo buscar(List<VerificadorBitacora.Hallazgo> lista,
                                                       @Nullable String carrito, String sku) {
        for (VerificadorBitacora.Hallazgo h : lista) {
            boolean mismoLugar = carrito == null ? h.carritoId == null : carrito.equals(h.carritoId);
            if (mismoLugar && sku.equals(h.productoId)) return h;
        }
        throw new AssertionError("Sin hallazgo para " + carrito + "/" + sku + ": " + lista);
    }

    private static String texto(RegistroBitacora r) {
        return (r.esBodega() ? "bodega" : r.getCarritoId()) + " " + r.getTipo();
    }

    private static String textos(List<RegistroBitacora> filas) {
        List<String> t = new ArrayList<>();
        for (RegistroBitacora r : filas) t.add(texto(r) + " " + r.getProductoId());
        return t.toString();
    }
}
