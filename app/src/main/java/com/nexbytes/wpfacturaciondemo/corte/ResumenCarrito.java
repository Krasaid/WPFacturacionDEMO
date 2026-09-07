package com.nexbytes.wpfacturaciondemo.corte;

public class ResumenCarrito {
    private String carritoId;
    private String nombreCarrito;
    private ResumenDiario resumen;

    public ResumenCarrito(String carritoId, String nombreCarrito, ResumenDiario resumen) {
        this.carritoId = carritoId;
        this.nombreCarrito = nombreCarrito;
        this.resumen = resumen;
    }

    public String getCarritoId() { return carritoId; }
    public String getNombreCarrito() { return nombreCarrito; }
    public ResumenDiario getResumen() { return resumen; }
}