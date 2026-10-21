package com.nexbytes.wpfacturaciondemo.inventario;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;

/**
 * Lo que va a pasar al fusionar un duplicado con el que se queda, leído del servidor justo antes
 * de confirmar. La transacción vuelve a leer todo: si algo cambió, pide revisar de nuevo.
 */
public class PlanFusion {

    /** Estado de un carrito antes de la fusión. */
    public static final class Carrito {
        private final String carritoId;
        private final String nombre;
        private final boolean existeSeQueda;
        private final long cantSeQueda;
        private final double baseSeQueda;
        private final double compraSeQueda;
        private final boolean existeDuplicado;
        private final long cantDuplicado;
        private final double baseDuplicado;
        private final double compraDuplicado;

        public Carrito(String carritoId, String nombre,
                       boolean existeSeQueda, long cantSeQueda, double baseSeQueda, double compraSeQueda,
                       boolean existeDuplicado, long cantDuplicado, double baseDuplicado, double compraDuplicado) {
            this.carritoId = carritoId;
            this.nombre = nombre;
            this.existeSeQueda = existeSeQueda;
            this.cantSeQueda = cantSeQueda;
            this.baseSeQueda = baseSeQueda;
            this.compraSeQueda = compraSeQueda;
            this.existeDuplicado = existeDuplicado;
            this.cantDuplicado = cantDuplicado;
            this.baseDuplicado = baseDuplicado;
            this.compraDuplicado = compraDuplicado;
        }

        public String getCarritoId() { return carritoId; }
        public String getNombre() { return nombre; }
        public boolean isExisteSeQueda() { return existeSeQueda; }
        public long getCantSeQueda() { return cantSeQueda; }
        public double getBaseSeQueda() { return baseSeQueda; }
        public boolean isExisteDuplicado() { return existeDuplicado; }
        public long getCantDuplicado() { return cantDuplicado; }
        public double getBaseDuplicado() { return baseDuplicado; }
    }

    private final ProductoInventario seQueda;
    private final ProductoInventario duplicado;
    private final boolean duplicadoEnCatalogo;
    private final List<Carrito> carritos;

    public PlanFusion(ProductoInventario seQueda, ProductoInventario duplicado,
                      boolean duplicadoEnCatalogo, List<Carrito> carritos) {
        this.seQueda = seQueda;
        this.duplicado = duplicado;
        this.duplicadoEnCatalogo = duplicadoEnCatalogo;
        this.carritos = Collections.unmodifiableList(carritos);
    }

    public ProductoInventario getSeQueda() { return seQueda; }
    public ProductoInventario getDuplicado() { return duplicado; }
    public boolean isDuplicadoEnCatalogo() { return duplicadoEnCatalogo; }

    /** Todos los carritos, tengan o no el duplicado (la transacción revisa todos). */
    public List<Carrito> getCarritos() { return carritos; }

    /** Carritos donde está el duplicado: ahí se mueven unidades. */
    public List<Carrito> getCarritosConDuplicado() {
        List<Carrito> r = new ArrayList<>();
        for (Carrito c : carritos) if (c.existeDuplicado) r.add(c);
        return r;
    }

    /** Resultado en un carrito con el duplicado, según la elección del admin para ese carrito. */
    public ReglasFusion.ResultadoCarrito resolver(Carrito c, @Nullable ReglasFusion.Eleccion eleccion) {
        return ReglasFusion.resolverCarrito(c.existeSeQueda, c.cantSeQueda, c.baseSeQueda, c.compraSeQueda,
                c.cantDuplicado, c.baseDuplicado, c.compraDuplicado,
                seQueda.getPrecioBase(), seQueda.getPrecioCompra(), eleccion);
    }

    /** Carritos en los que el admin tiene que elegir precio antes de confirmar. */
    public List<Carrito> getConflictosDePrecio(Map<String, ReglasFusion.Eleccion> elecciones) {
        List<Carrito> r = new ArrayList<>();
        for (Carrito c : getCarritosConDuplicado()) {
            if (resolver(c, elecciones.get(c.carritoId)).requiereEleccion()) r.add(c);
        }
        return r;
    }
}
