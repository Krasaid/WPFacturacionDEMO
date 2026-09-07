package com.nexbytes.wpfacturaciondemo.corte;

import com.google.firebase.firestore.DocumentSnapshot;

public class VentaResumen {
    private String productoId;
    private String nombreProducto;
    private String vendedorId;
    private String vendedorNombre;
    private double gananciaVendedor;

    public static VentaResumen desde(DocumentSnapshot doc) {
        VentaResumen v = new VentaResumen();
        v.productoId = doc.getString("producto_id");
        v.nombreProducto = doc.getString("nombre_producto");
        v.vendedorId = doc.getString("vendedor_id");
        v.vendedorNombre = doc.getString("vendedor_nombre");
        Double g = doc.getDouble("ganancia_vendedor");
        v.gananciaVendedor = g != null ? g : 0;
        return v;
    }

    // setters
    public void setNombreProducto(String nombre) { this.nombreProducto = nombre; }
    public void setVendedorNombre(String nombre) { this.vendedorNombre = nombre; }
    public void setGananciaVendedor(double ganancia) { this.gananciaVendedor = ganancia; }

    // getters
    public String getProductoId() { return productoId; }
    public String getNombreProducto() { return nombreProducto; }
    public String getVendedorId() { return vendedorId; }
    public String getVendedorNombre() { return vendedorNombre; }
    public double getGananciaVendedor() { return gananciaVendedor; }
}