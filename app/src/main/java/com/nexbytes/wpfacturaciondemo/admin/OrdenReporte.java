package com.nexbytes.wpfacturaciondemo.admin;

public enum OrdenReporte {
    UNIDADES("Más unidades vendidas"),
    RECAUDADO("Mayor recaudación"),
    GANANCIA("Mayor ganancia"),
    ROTACION("Mayor rotación");

    public final String etiqueta;
    OrdenReporte(String etiqueta) { this.etiqueta = etiqueta; }
}
