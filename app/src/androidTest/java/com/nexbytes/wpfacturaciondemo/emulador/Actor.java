package com.nexbytes.wpfacturaciondemo.emulador;

import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.inventario.FusionRepository;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.inventario.PlanFusion;
import com.nexbytes.wpfacturaciondemo.vendedor.ItemTicket;
import com.nexbytes.wpfacturaciondemo.vendedor.VentasRepository;

import java.util.Collections;
import java.util.HashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;

/** Un usuario simulado: su FirebaseApp, su sesión y los repositorios reales de la app. */
public final class Actor {

    private static final int ESPERA_SEGUNDOS = 120;

    public static final class Resultado {
        public final boolean ok;
        public final String detalle;

        Resultado(boolean ok, String detalle) {
            this.ok = ok;
            this.detalle = detalle;
        }

        @Override public String toString() {
            return (ok ? "ok" : "rechazado") + (detalle != null ? " (" + detalle + ")" : "");
        }
    }

    public final String uid;
    public final String nombre;
    public final String rol;
    public final EntornoEmulador.Instancias firebase;
    public final SessionManager sesion = SessionManager.nuevaInstancia();
    public final VentasRepository ventas;
    public final InventarioRepository inventario;
    public final FusionRepository fusion;

    Actor(String uid, String nombre, String rol, EntornoEmulador.Instancias firebase) {
        this.uid = uid;
        this.nombre = nombre;
        this.rol = rol;
        this.firebase = firebase;
        ventas = new VentasRepository(firebase.firestore, sesion);
        inventario = new InventarioRepository(firebase.firestore, sesion);
        fusion = new FusionRepository(firebase.firestore, sesion);
    }

    public void usarCarrito(String carritoId) {
        sesion.iniciarSesion(uid, rol, nombre, carritoId, false);
    }

    /** Venta de una línea; en detalle queda el id de la venta si se registró. */
    public Resultado vender(String sku, String nombreProducto, double precio, int cantidad) {
        return vender(ventas.nuevoIdVenta(), sku, nombreProducto, precio, cantidad);
    }

    /**
     * Venta de una línea con el id indicado, como un reintento de la app. Si falla, detalle es
     * "sin confirmar: ..." o "rechazada: ..." según lo que la app le diría al vendedor.
     */
    public Resultado vender(String ventaId, String sku, String nombreProducto, double precio, int cantidad) {
        ItemTicket item = new ItemTicket(sku, nombreProducto, precio, cantidad, 0);
        return esperar(salida -> ventas.crearTicket(ventaId, Collections.singletonList(item),
                new VentasRepository.VentaCallback() {
                    @Override public void onExito(String ticketId) {
                        salida.accept(new Resultado(true, ticketId));
                    }
                    @Override public void onError(String mensaje, boolean sinConfirmar) {
                        salida.accept(new Resultado(false, (sinConfirmar ? "sin confirmar: " : "rechazada: ") + mensaje));
                    }
                }));
    }

    /** Resultado.detalle: "guardada", "no guardada" o "sin respuesta". */
    public Resultado comprobarVenta(String ventaId) {
        return esperar(salida -> ventas.comprobarVenta(ventaId, new VentasRepository.ComprobacionCallback() {
            @Override public void onGuardada() { salida.accept(new Resultado(true, "guardada")); }
            @Override public void onNoGuardada() { salida.accept(new Resultado(true, "no guardada")); }
            @Override public void onSinRespuesta() { salida.accept(new Resultado(false, "sin respuesta")); }
        }));
    }

    public Resultado anular(String ventaId) {
        return esperar(salida -> ventas.anularVenta(ventaId, new VentasRepository.SimpleCallback() {
            @Override public void onExito() { salida.accept(new Resultado(true, null)); }
            @Override public void onError(String mensaje) { salida.accept(new Resultado(false, mensaje)); }
        }));
    }

    public Resultado enviar(String sku, String carritoId, long cantidad) {
        return enviar(inventario.nuevoIdEnvio(carritoId), sku, carritoId, cantidad);
    }

    public String nuevoIdEnvio(String carritoId) {
        return inventario.nuevoIdEnvio(carritoId);
    }

    /** Resultado.detalle: "aplicado", "no aplicado" o "sin respuesta". */
    public Resultado comprobarEnvio(String carritoId, String operacionId) {
        return esperar(salida -> inventario.comprobarEnvio(carritoId, operacionId,
                new InventarioRepository.ComprobacionEnvioCallback() {
                    @Override public void onAplicado() { salida.accept(new Resultado(true, "aplicado")); }
                    @Override public void onNoAplicado() { salida.accept(new Resultado(true, "no aplicado")); }
                    @Override public void onSinRespuesta() { salida.accept(new Resultado(false, "sin respuesta")); }
                }));
    }

    public Resultado enviar(String operacionId, String sku, String carritoId, long cantidad) {
        return esperar(salida -> inventario.transferirStockACarrito(operacionId, sku, carritoId, cantidad, null,
                new InventarioRepository.EnvioCallback() {
                    @Override public void onExito() { salida.accept(new Resultado(true, null)); }
                    @Override public void onPrecioDistinto(double precioCarrito, double precioInventario) {
                        salida.accept(new Resultado(false, "precio distinto"));
                    }
                    @Override public void onError(String mensaje, boolean sinConfirmar) {
                        salida.accept(new Resultado(false, mensaje));
                    }
                }));
    }

    public Resultado retirar(String sku, String carritoId) {
        return esperar(salida -> inventario.retirarStockDeCarrito(sku, carritoId, simple(salida)));
    }

    public Resultado eliminar(String sku) {
        return esperar(salida -> inventario.eliminarProducto(sku, simple(salida)));
    }

    public Resultado reactivarYAgregar(String sku, long cantidad) {
        return esperar(salida -> inventario.reactivarYAgregarStock(sku, cantidad, simple(salida)));
    }

    public Resultado agregarStock(String sku, long cantidad) {
        return esperar(salida -> inventario.agregarStockAlmacen(sku, cantidad, simple(salida)));
    }

    public Resultado crearProducto(String sku, String nombreProducto, double precioBase, long stockInicial) {
        return esperar(salida -> inventario.crearProducto(sku, nombreProducto, precioBase * 0.6, precioBase,
                stockInicial, 0, simple(salida)));
    }

    /** Fusiona el duplicado en el que se queda. Sirve con precios iguales: no hay elecciones. */
    public Resultado fusionar(String seQuedaId, String duplicadoId) {
        return esperar(salida -> fusion.prepararPlan(seQuedaId, duplicadoId, new FusionRepository.PlanCallback() {
            @Override public void onExito(PlanFusion plan) {
                fusion.fusionar(plan, new HashMap<>(), new FusionRepository.FusionCallback() {
                    @Override public void onExito(boolean despublicar) { salida.accept(new Resultado(true, null)); }
                    @Override public void onPlanCambio() { salida.accept(new Resultado(false, "el plan cambió")); }
                    @Override public void onError(String mensaje) { salida.accept(new Resultado(false, mensaje)); }
                });
            }
            @Override public void onError(String mensaje) { salida.accept(new Resultado(false, mensaje)); }
        }));
    }

    private static InventarioRepository.SimpleCallback simple(java.util.function.Consumer<Resultado> salida) {
        return new InventarioRepository.SimpleCallback() {
            @Override public void onExito() { salida.accept(new Resultado(true, null)); }
            @Override public void onError(String mensaje) { salida.accept(new Resultado(false, mensaje)); }
        };
    }

    private interface Operacion {
        void lanzar(java.util.function.Consumer<Resultado> salida);
    }

    private Resultado esperar(Operacion operacion) {
        EntornoEmulador.exigirFirestore(firebase.firestore);
        EntornoEmulador.exigirAuth(firebase.auth);
        CountDownLatch listo = new CountDownLatch(1);
        AtomicReference<Resultado> resultado = new AtomicReference<>();
        operacion.lanzar(r -> {
            resultado.compareAndSet(null, r);
            listo.countDown();
        });
        try {
            if (!listo.await(ESPERA_SEGUNDOS, TimeUnit.SECONDS)) {
                throw new AssertionError(nombre + ": la operación no terminó en " + ESPERA_SEGUNDOS + " s");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new AssertionError("Interrumpido", e);
        }
        return resultado.get();
    }
}
