package com.nexbytes.wpfacturaciondemo.inventario;

import java.util.Collections;
import java.util.List;

/** Un producto dentro de un grupo de posibles duplicados, con lo que el admin necesita para decidir. */
public class FichaDuplicado {

    /** Unidades del producto en un carrito. */
    public static final class EnCarrito {
        private final String carritoId;
        private final String nombreCarrito;
        private final long unidades;

        public EnCarrito(String carritoId, String nombreCarrito, long unidades) {
            this.carritoId = carritoId;
            this.nombreCarrito = nombreCarrito;
            this.unidades = unidades;
        }

        public String getCarritoId() { return carritoId; }
        public String getNombreCarrito() { return nombreCarrito; }
        public long getUnidades() { return unidades; }
    }

    private final ProductoInventario producto;
    private final List<EnCarrito> carritos;
    private final long ventas;
    private final boolean ventasConLimite;
    private final Boolean enCatalogo;

    /**
     * @param ventas líneas de venta con este producto_id (incluye anuladas); -1 si no se pudo contar
     * @param ventasConLimite el conteo llegó al límite: hay al menos {@code ventas}
     * @param enCatalogo catalogo_publico/{id} activo; null si no se pudo leer
     */
    public FichaDuplicado(ProductoInventario producto, List<EnCarrito> carritos, long ventas,
                          boolean ventasConLimite, Boolean enCatalogo) {
        this.producto = producto;
        this.carritos = Collections.unmodifiableList(carritos);
        this.ventas = ventas;
        this.ventasConLimite = ventasConLimite;
        this.enCatalogo = enCatalogo;
    }

    public ProductoInventario getProducto() { return producto; }
    public List<EnCarrito> getCarritos() { return carritos; }
    public long getVentas() { return ventas; }
    public boolean isVentasConLimite() { return ventasConLimite; }
    public Boolean getEnCatalogo() { return enCatalogo; }

    public long getUnidadesEnCarritos() {
        long total = 0;
        for (EnCarrito c : carritos) total += c.getUnidades();
        return total;
    }

    /** Bodega + todos los carritos. */
    public long getStockTotal() {
        return producto.getStockAlmacen() + getUnidadesEnCarritos();
    }
}
