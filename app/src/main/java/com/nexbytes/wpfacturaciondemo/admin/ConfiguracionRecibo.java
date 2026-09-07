package com.nexbytes.wpfacturaciondemo.admin;

import com.google.firebase.firestore.DocumentSnapshot;

public class ConfiguracionRecibo {
    private String cabecera;
    private String piePagina;
    private boolean mostrarVendedor = true;
    private boolean mostrarCarrito = false;
    private String logoBase64;

    public static ConfiguracionRecibo porDefecto() {
        ConfiguracionRecibo c = new ConfiguracionRecibo();
        c.cabecera = "WP FACTURACIÓN";
        c.piePagina = "¡Gracias por su compra!";
        return c;
    }

    public static ConfiguracionRecibo desde(DocumentSnapshot doc) {
        ConfiguracionRecibo c = new ConfiguracionRecibo();
        c.cabecera = doc.getString("cabecera") != null ? doc.getString("cabecera") : "WP FACTURACIÓN";
        c.piePagina = doc.getString("pie_pagina") != null ? doc.getString("pie_pagina") : "";
        c.mostrarVendedor = !Boolean.FALSE.equals(doc.getBoolean("mostrar_vendedor"));
        c.mostrarCarrito = Boolean.TRUE.equals(doc.getBoolean("mostrar_carrito"));
        c.logoBase64 = doc.getString("logo_base64");
        return c;
    }

    public String getCabecera() { return cabecera; }
    public void setCabecera(String cabecera) { this.cabecera = cabecera; }

    public String getPiePagina() { return piePagina; }
    public void setPiePagina(String piePagina) { this.piePagina = piePagina; }

    public boolean isMostrarVendedor() { return mostrarVendedor; }
    public void setMostrarVendedor(boolean mostrarVendedor) { this.mostrarVendedor = mostrarVendedor; }

    public boolean isMostrarCarrito() { return mostrarCarrito; }
    public void setMostrarCarrito(boolean mostrarCarrito) { this.mostrarCarrito = mostrarCarrito; }

    public String getLogoBase64() { return logoBase64; }
    public void setLogoBase64(String logoBase64) { this.logoBase64 = logoBase64; }
}