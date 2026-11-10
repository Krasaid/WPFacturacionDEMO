package com.nexbytes.wpfacturaciondemo.emulador;

import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.CARRITO_2;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.PRECIO;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.admin;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.producto;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.reportar;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor1;
import static com.nexbytes.wpfacturaciondemo.emulador.BancoPruebas.vendedor2;
import static org.junit.Assert.assertTrue;

import android.os.Bundle;
import android.util.Log;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.BeforeClass;
import org.junit.Test;
import org.junit.runner.RunWith;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Operaciones aleatorias concurrentes sobre pocos productos. Tras cada lote comprueba:
 * maestro + carritos + vendidas no anuladas = stock inicial + stock agregado; nada negativo;
 * cada variación de un carrito o de la bodega explicada por exactamente un movimiento.
 *
 * Argumentos: invariante_n (1000), invariante_semilla (hora actual), invariante_hilos (4),
 * invariante_lote (50).
 */
@RunWith(AndroidJUnit4.class)
public class InvarianteStockTest {

    private static final String TAG = "WP_INVARIANTE";
    private static final String[] PRODUCTOS = {"A", "B", "C", "D"};
    private static final String[][] FUSIONES = {{"A", "C"}, {"B", "D"}};
    private static final long STOCK_INICIAL = 300;

    private final AtomicLong agregado = new AtomicLong();
    private long stockInicialProducto = STOCK_INICIAL;
    private final List<String> ventasRegistradas = Collections.synchronizedList(new ArrayList<>());
    private final List<String> bitacora = Collections.synchronizedList(new ArrayList<>());
    private final Map<String, AtomicInteger> cuentas = Collections.synchronizedMap(new TreeMap<>());
    private final Map<String, AtomicInteger> motivos = Collections.synchronizedMap(new TreeMap<>());

    @BeforeClass
    public static void prepararUsuarios() throws Exception {
        BancoPruebas.preparar();
    }

    private interface Operacion {
        String nombre();
        Actor.Resultado ejecutar(Random azar);
    }

    private static long argumento(Bundle argumentos, String nombre, long porDefecto) {
        String valor = argumentos.getString(nombre);
        return valor != null ? Long.parseLong(valor) : porDefecto;
    }

    @Test
    public void elStockSeConservaBajoConcurrencia() throws Exception {
        Bundle argumentos = InstrumentationRegistry.getArguments();
        int total = (int) argumento(argumentos, "invariante_n", 1000);
        long semilla = argumento(argumentos, "invariante_semilla", System.currentTimeMillis());
        int hilos = (int) argumento(argumentos, "invariante_hilos", 4);
        int lote = (int) argumento(argumentos, "invariante_lote", 50);
        Log.i(TAG, "INICIO n=" + total + " semilla=" + semilla + " hilos=" + hilos + " lote=" + lote);

        BancoPruebas.reiniciar();
        for (String sku : PRODUCTOS) producto(sku, "Raqueta " + sku, STOCK_INICIAL);
        long inicial = STOCK_INICIAL * PRODUCTOS.length;

        Random generador = new Random(semilla);
        List<Operacion> operaciones = new ArrayList<>();
        for (int i = 0; i < total; i++) operaciones.add(generar(generador));

        ExecutorService pool = Executors.newFixedThreadPool(hilos);
        long inicio = System.currentTimeMillis();
        try {
            for (int desde = 0; desde < total; desde += lote) {
                List<Future<?>> enCurso = new ArrayList<>();
                for (int i = desde; i < Math.min(desde + lote, total); i++) {
                    Operacion operacion = operaciones.get(i);
                    Random azar = new Random(semilla * 31 + i);
                    int numero = i;
                    enCurso.add(pool.submit(() -> ejecutar(numero, operacion, azar)));
                }
                for (Future<?> futuro : enCurso) futuro.get();
                int hechas = Math.min(desde + lote, total);
                comprobar(inicial, semilla, hechas);
                if (hechas % 200 == 0 || hechas == total) verificarPanelDeBitacora(semilla, hechas);
            }
        } finally {
            pool.shutdown();
        }

        long segundos = (System.currentTimeMillis() - inicio) / 1000;
        String resumen = "n=" + total + " semilla=" + semilla + " en " + segundos + " s; " + cuentas;
        Log.i(TAG, "FIN " + resumen);
        Log.i(TAG, "MOTIVOS " + motivos);
        reportar("Invariante", "conservación, sin negativos, un movimiento por variación", resumen, "OK");
    }

    private void ejecutar(int numero, Operacion operacion, Random azar) {
        Actor.Resultado resultado = operacion.ejecutar(azar);
        String tipo = operacion.nombre().split(" ")[0];
        String clave = tipo + (resultado.ok ? " ok" : " rechazada");
        cuentas.computeIfAbsent(clave, k -> new AtomicInteger()).incrementAndGet();
        if (!resultado.ok) {
            if (resultado.detalle != null && resultado.detalle.contains("PERMISSION_DENIED")) {
                Log.w(TAG, "DENEGADA " + numero + " " + operacion.nombre() + " -> " + resultado.detalle.replace('\n', ' '));
            }
            motivos.computeIfAbsent(tipo + ": " + motivo(resultado.detalle), k -> new AtomicInteger()).incrementAndGet();
        }
        bitacora.add(numero + " " + operacion.nombre() + " -> " + resultado);
    }

    /** Agrupa los mensajes: el nombre del producto y los detalles de la regla no importan aquí. */
    private static String motivo(String detalle) {
        if (detalle == null) return "sin detalle";
        String texto = detalle.replaceAll("Raqueta [A-D]", "X").split("\n")[0];
        return texto.length() > 60 ? texto.substring(0, 60) : texto;
    }

    private Operacion generar(Random azar) {
        int tipo = azar.nextInt(100);
        String sku = PRODUCTOS[azar.nextInt(PRODUCTOS.length)];
        Actor vendedor = azar.nextBoolean() ? vendedor1 : vendedor2;
        String carrito = azar.nextBoolean() ? CARRITO_1 : CARRITO_2;
        int cantidad = 1 + azar.nextInt(3);
        if (tipo < 40) return venta(vendedor, sku, cantidad);
        if (tipo < 55) return anulacion(azar.nextBoolean() ? admin : vendedor);
        if (tipo < 75) return envio(sku, carrito, 1 + azar.nextInt(10));
        if (tipo < 83) return retiro(sku, carrito);
        if (tipo < 98) return agregar(sku, 1 + azar.nextInt(5));
        String[] par = FUSIONES[azar.nextInt(FUSIONES.length)];
        return fusion(par[0], par[1]);
    }

    private Operacion venta(Actor actor, String sku, int cantidad) {
        return nueva("VENTA " + actor.nombre + " " + sku + " x" + cantidad, azar -> {
            Actor.Resultado r = actor.vender(sku, "Raqueta " + sku, PRECIO, cantidad);
            if (r.ok) ventasRegistradas.add(r.detalle);
            return r;
        });
    }

    private Operacion anulacion(Actor actor) {
        return nueva("ANULAR por " + actor.nombre, azar -> {
            String ventaId;
            synchronized (ventasRegistradas) {
                if (ventasRegistradas.isEmpty()) return new Actor.Resultado(false, "sin ventas");
                ventaId = ventasRegistradas.get(azar.nextInt(ventasRegistradas.size()));
            }
            return actor.anular(ventaId);
        });
    }

    private Operacion envio(String sku, String carrito, int cantidad) {
        return nueva("ENVIO " + sku + " x" + cantidad + " a " + carrito, azar -> admin.enviar(sku, carrito, cantidad));
    }

    private Operacion retiro(String sku, String carrito) {
        return nueva("RETIRO " + sku + " de " + carrito, azar -> admin.retirar(sku, carrito));
    }

    private Operacion agregar(String sku, int cantidad) {
        return nueva("AGREGAR " + sku + " +" + cantidad, azar -> {
            Actor.Resultado r = admin.agregarStock(sku, cantidad);
            if (r.ok) agregado.addAndGet(cantidad);
            return r;
        });
    }

    private Operacion fusion(String seQueda, String duplicado) {
        return nueva("FUSION " + duplicado + " en " + seQueda, azar -> admin.fusionar(seQueda, duplicado));
    }

    private interface Cuerpo {
        Actor.Resultado correr(Random azar);
    }

    private static Operacion nueva(String nombre, Cuerpo cuerpo) {
        return new Operacion() {
            @Override public String nombre() { return nombre; }
            @Override public Actor.Resultado ejecutar(Random azar) { return cuerpo.correr(azar); }
        };
    }

    /** Si esta prueba falla, un resultado verde del invariante no significaría nada. */
    @Test
    public void laComprobacionDetectaCambiosSinMovimiento() throws Exception {
        BancoPruebas.reiniciar();
        stockInicialProducto = 10;
        producto("A", "Raqueta A", 10);
        assertTrue(admin.enviar("A", CARRITO_1, 9).ok);
        assertTrue("Debe cuadrar antes de manipular", problemas(10).isEmpty());

        // Salta los repositorios: baja el stock sin venta ni movimiento, como permiten las reglas
        EntornoEmulador.esperar(vendedor1.firebase.firestore.collection("carritos").document(CARRITO_1)
                .collection("stock").document("A").update("cantidad_disponible", 1L));

        List<String> detectados = problemas(10);
        assertTrue(detectados.toString(), detectados.stream().anyMatch(p -> p.startsWith("Conservación")));
        assertTrue(detectados.toString(), detectados.stream().anyMatch(p -> p.contains("bitácora")));
        reportar("Invariante: detecta un 9 → 1 sin movimiento", "detectado por suma y por bitácora",
                detectados.toString(), "OK");
    }

    /** Igual que la anterior, para la bodega: un cambio directo de stock_almacen debe saltar. */
    @Test
    public void laComprobacionDetectaCambiosEnBodegaSinMovimiento() throws Exception {
        BancoPruebas.reiniciar();
        stockInicialProducto = 10;
        producto("A", "Raqueta A", 10);
        assertTrue(admin.enviar("A", CARRITO_1, 4).ok);
        assertTrue("Debe cuadrar antes de manipular", problemas(10).isEmpty());

        EntornoEmulador.esperar(admin.firebase.firestore.collection("inventario_maestro").document("A")
                .update("stock_almacen", 1L));

        List<String> detectados = problemas(10);
        assertTrue(detectados.toString(), detectados.stream().anyMatch(p -> p.contains("bitácora del maestro")));
        reportar("Invariante: detecta un 6 → 1 en bodega sin movimiento", "detectado por la bitácora del maestro",
                detectados.toString(), "OK");
    }

    private void comprobar(long inicial, long semilla, int hechas) throws Exception {
        List<String> problemas = problemas(inicial);
        Log.i(TAG, "LOTE hechas=" + hechas + " agregado=" + agregado.get() + " problemas=" + problemas.size());

        if (!problemas.isEmpty()) {
            Log.e(TAG, "FALLA semilla=" + semilla + " tras " + hechas + " operaciones");
            for (String problema : problemas) Log.e(TAG, "PROBLEMA " + problema);
            synchronized (bitacora) {
                for (String linea : bitacora) Log.e(TAG, "OP " + linea);
            }
        }
        assertTrue("Semilla " + semilla + " tras " + hechas + " operaciones: " + problemas, problemas.isEmpty());
    }

    /**
     * "Verificar inventario" del panel de bitácora sobre lo que dejó el invariante: no puede marcar
     * ningún cambio sin registro. Los productos se crean sin movimiento de creación, así que la bodega
     * empieza con un inicio del registro por producto.
     */
    private void verificarPanelDeBitacora(long semilla, int hechas) throws Exception {
        BitacoraTest.Resultado r = BitacoraTest.verificar();
        List<String> errores = new ArrayList<>();
        int inicios = 0;
        for (com.nexbytes.wpfacturaciondemo.inventario.VerificadorBitacora.Hallazgo h : r.hallazgos) {
            if (h.esError()) errores.add(h.toString());
            else inicios++;
        }
        Log.i(TAG, "VERIFICAR hechas=" + hechas + " lugares=" + r.lugares + " errores=" + errores.size()
                + " inicios=" + inicios);
        assertTrue("Semilla " + semilla + " tras " + hechas + " operaciones, Verificar marcó: " + errores,
                errores.isEmpty());
        // Por producto: la misma conclusión, mirando solo su cadena
        for (String sku : PRODUCTOS) {
            for (com.nexbytes.wpfacturaciondemo.inventario.VerificadorBitacora.Hallazgo h
                    : BitacoraTest.verificarProducto(sku).hallazgos) {
                if (h.esError()) errores.add("producto " + sku + ": " + h);
            }
        }
        assertTrue("Semilla " + semilla + " tras " + hechas + " operaciones, Verificar por producto marcó: " + errores,
                errores.isEmpty());
        // Cuadre de hoy en los dos carritos y en la bodega: ninguna diferencia
        for (String lugar : new String[]{CARRITO_1, CARRITO_2, null}) {
            com.nexbytes.wpfacturaciondemo.inventario.CuadreRepository.Resultado cuadre = CuadreTest.cuadrar(lugar);
            for (com.nexbytes.wpfacturaciondemo.inventario.CuadreInventario.Fila f : cuadre.filas) {
                if (f.tieneDiferencia()) {
                    errores.add("cuadre " + (lugar != null ? lugar : "bodega") + ": " + f);
                }
            }
        }
        assertTrue("Semilla " + semilla + " tras " + hechas + " operaciones, el cuadre no cuadra: " + errores,
                errores.isEmpty());
        if (hechas == 200) {
            reportar("Bitácora: Verificar tras 200 operaciones del invariante", "sin cambios sin registro",
                    r.lugares + " lugares, " + errores.size() + " errores, " + inicios + " inicios", "OK");
        }
    }

    private List<String> problemas(long inicial) throws Exception {
        List<String> problemas = new ArrayList<>();
        Map<String, Long> maestro = Estado.maestro();
        Map<String, Long> carrito1 = Estado.carrito(CARRITO_1);
        Map<String, Long> carrito2 = Estado.carrito(CARRITO_2);
        long vendidas = Estado.vendidasNoAnuladas();

        long enMaestro = 0;
        for (Map.Entry<String, Long> e : maestro.entrySet()) {
            enMaestro += e.getValue();
            if (e.getValue() < 0) problemas.add("Maestro negativo: " + e);
        }
        long enCarritos = suma(carrito1) + suma(carrito2);
        long esperado = inicial + agregado.get();
        if (enMaestro + enCarritos + vendidas != esperado) {
            problemas.add("Conservación: maestro " + enMaestro + " + carritos " + enCarritos + " + vendidas "
                    + vendidas + " != " + esperado);
        }
        problemas.addAll(Estado.problemasCadena(CARRITO_1));
        problemas.addAll(Estado.problemasCadena(CARRITO_2));
        problemas.addAll(Estado.ventasSinMovimiento());
        for (Map.Entry<String, Long> e : maestro.entrySet()) {
            problemas.addAll(Estado.problemasCadenaMaestro(e.getKey(), stockInicialProducto, e.getValue()));
        }
        Log.i(TAG, "SUMA maestro=" + enMaestro + " carritos=" + enCarritos + " vendidas=" + vendidas
                + " esperado=" + esperado);
        return problemas;
    }

    private static long suma(Map<String, Long> stock) {
        long total = 0;
        for (long cantidad : stock.values()) total += cantidad;
        return total;
    }
}
