package com.nexbytes.wpfacturaciondemo.inventario;

import com.google.firebase.firestore.DocumentSnapshot;

public class ItemStockCarrito {
    public static ItemStockCarrito desdeLocal(org.json.JSONObject row) {
        ItemStockCarrito item = new ItemStockCarrito();
        item.sku = row.optString("sku");
        item.nombreProducto = row.optString("nombre_producto");
        item.precioBaseCongelado = row.optDouble("precio_base_congelado");
        item.cantidadDisponible = row.optLong("cantidad_disponible");
        item.descuentoMax = row.optLong("descuento_max");
        return item;
    }
    private String sku;
    private String nombreProducto;
    private double precioBaseCongelado;
    private long cantidadDisponible;
    private long descuentoMax;

    public static ItemStockCarrito desde(DocumentSnapshot doc) {
        ItemStockCarrito i = new ItemStockCarrito();
        i.sku = doc.getId();
        i.nombreProducto = doc.getString("nombre_producto");
        Double pbc = doc.getDouble("precio_base_congelado");
        i.precioBaseCongelado = pbc != null ? pbc : 0;
        Long cd = doc.getLong("cantidad_disponible");
        i.cantidadDisponible = cd != null ? cd : 0;
        Long dm = doc.getLong("descuento_max");
        i.descuentoMax = dm != null ? dm : 0;
        return i;
    }

    public String getSku() { return sku; }
    public String getNombreProducto() { return nombreProducto; }
    public double getPrecioBaseCongelado() { return precioBaseCongelado; }
    public long getCantidadDisponible() { return cantidadDisponible; }
    public long getDescuentoMax() { return descuentoMax; }
    public boolean permiteDescuento() { return descuentoMax > 0; }
}
