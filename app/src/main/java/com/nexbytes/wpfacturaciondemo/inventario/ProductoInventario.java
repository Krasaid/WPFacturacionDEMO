package com.nexbytes.wpfacturaciondemo.inventario;

import com.google.firebase.firestore.DocumentSnapshot;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ProductoInventario {
    private String sku;
    private String nombre;
    private double precioCompra;
    private double precioBase;
    private boolean activo;
    private long stockAlmacen;
    private long descuentoMax;
    private List<String> noDuplicadoDe = Collections.emptyList();
    private String fusionadoEn;

    public static ProductoInventario desde(DocumentSnapshot doc) {
        ProductoInventario p = new ProductoInventario();
        p.sku = doc.getId();
        p.nombre = doc.getString("nombre");
        Double pc = doc.getDouble("precio_compra");
        p.precioCompra = pc != null ? pc : 0;
        Double pb = doc.getDouble("precio_base");
        p.precioBase = pb != null ? pb : 0;
        p.activo = Boolean.TRUE.equals(doc.getBoolean("activo"));
        Long sa = doc.getLong("stock_almacen");
        p.stockAlmacen = sa != null ? sa : 0;
        Long dm = doc.getLong("descuento_max");
        p.descuentoMax = dm != null ? dm : 0;
        p.fusionadoEn = doc.getString("fusionado_en");
        Object marcados = doc.get("no_duplicado_de");
        if (marcados instanceof List) {
            List<String> ids = new ArrayList<>();
            for (Object o : (List<?>) marcados) if (o instanceof String) ids.add((String) o);
            p.noDuplicadoDe = ids;
        }
        return p;
    }

    public String getSku() { return sku; }
    public String getNombre() { return nombre; }
    public double getPrecioBase() { return precioBase; }
    public boolean isActivo() { return activo; }
    public long getStockAlmacen() { return stockAlmacen; }
    public long getDescuentoMax() { return descuentoMax; }
    public double getPrecioCompra() { return precioCompra; }
    /** Ids marcados por el admin como "no son el mismo" producto (revisión de duplicados). */
    public List<String> getNoDuplicadoDe() { return noDuplicadoDe; }
    /** Id del producto con el que se fusionó (inactivo); null si no fue fusionado. */
    public String getFusionadoEn() { return fusionadoEn; }
}