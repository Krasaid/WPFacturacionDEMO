package com.nexbytes.wpfacturaciondemo.vendedor;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.DocumentSnapshot;

import java.util.Date;
import java.util.List;

public class Venta {
    private String id;
    private String vendedorId;
    private String vendedorNombre;
    private String carritoId;
    private Date timestamp;
    private String fecha;
    private double totalTicket;
    private double gananciaEmpresaTotal;
    private double gananciaVendedorTotal;
    private double costoTotal;
    private double gananciaNetaTotal;
    private boolean costoIncompleto;
    private String resumenProductos;
    private boolean impreso;
    private boolean anulada;
    private Date anuladaEn;

    private List<ItemVenta> items;

    public static class ItemVenta {
        public String nombreProducto;
        public int cantidad;
        public double precioVentaUnitario;
        public double precioListaUnitario;
        public int descuentoPorcentaje;
        public double descuentoMonto;
        public double precioBaseUnitario;
        public double subtotal;
        public double gananciaVendedor;
    }

    public static Venta desde(DocumentSnapshot doc) {
        Venta v = new Venta();
        v.id = doc.getId();
        v.vendedorId = doc.getString("vendedor_id");
        v.vendedorNombre = doc.getString("vendedor_nombre");
        v.carritoId = doc.getString("carrito_id");
        v.fecha = doc.getString("fecha");
        v.resumenProductos = doc.getString("resumen_productos");
        
        v.totalTicket = valorODouble(doc.get("total_ticket"));
        v.gananciaEmpresaTotal = valorODouble(doc.get("ganancia_empresa_total"));
        v.gananciaVendedorTotal = valorODouble(doc.get("ganancia_vendedor_total"));
        v.costoTotal = valorODouble(doc.get("costo_total"));
        v.gananciaNetaTotal = valorODouble(doc.get("ganancia_neta_total"));
        
        v.impreso = Boolean.TRUE.equals(doc.getBoolean("impreso"));
        v.anulada = Boolean.TRUE.equals(doc.getBoolean("anulada"));
        
        // Marca como incompleto si el ticket no tiene el campo de costo
        v.costoIncompleto = !doc.contains("costo_total")
                || Boolean.TRUE.equals(doc.getBoolean("costo_incompleto"));

        Timestamp tsAnul = doc.getTimestamp("anulada_en");
        v.anuladaEn = tsAnul != null ? tsAnul.toDate() : null;

        Timestamp ts = doc.getTimestamp("timestamp");
        v.timestamp = ts != null ? ts.toDate() : new Date();
        return v;
    }

    private static double valorODouble(Object valor) {
        return valor != null ? ((Number) valor).doubleValue() : 0;
    }

    // getters
    public String getId() { return id; }
    public String getVendedorId() { return vendedorId; }
    public String getVendedorNombre() { return vendedorNombre != null ? vendedorNombre : "Vendedor"; }
    public String getCarritoId() { return carritoId; }
    public Date getTimestamp() { return timestamp; }
    public String getFecha() { return fecha; }
    public double getTotalTicket() { return totalTicket; }
    public double getGananciaEmpresaTotal() { return gananciaEmpresaTotal; }
    public double getGananciaVendedorTotal() { return gananciaVendedorTotal; }
    public String getResumenProductos() { return resumenProductos; }
    public boolean isImpreso() { return impreso; }
    public boolean isAnulada() { return anulada; }
    public Date getAnuladaEn() { return anuladaEn; }
    public double getCostoTotal() { return costoTotal; }
    public double getGananciaNetaTotal() { return gananciaNetaTotal; }
    public boolean isCostoIncompleto() { return costoIncompleto; }

    public List<ItemVenta> getItems() { return items; }
    public void setItems(List<ItemVenta> items) { this.items = items; }
    
    // Método temporal de compatibilidad para evitar romper código viejo
    public String getNombreProducto() { return resumenProductos; }
    public int getCantidad() { return items != null ? items.size() : 0; }
    public double getPrecioVentaUnitario() { return 0; }
}
