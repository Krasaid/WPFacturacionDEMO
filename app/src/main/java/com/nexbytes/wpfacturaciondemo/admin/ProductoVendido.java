package com.nexbytes.wpfacturaciondemo.admin;

public class ProductoVendido {
    private String sku;
    private String nombre;
    private int unidadesVendidas;
    private double totalRecaudado;
    private double gananciaEmpresa;
    private double gananciaVendedor;
    private int vecesEnTickets;

    public ProductoVendido(String sku, String nombre) {
        this.sku = sku;
        this.nombre = nombre;
    }

    public void acumular(int cantidad, double subtotal, double gEmpresa, double gVendedor) {
        this.unidadesVendidas += cantidad;
        this.totalRecaudado += subtotal;
        this.gananciaEmpresa += gEmpresa;
        this.gananciaVendedor += gVendedor;
        this.vecesEnTickets++;
    }

    public String getSku() { return sku; }
    public String getNombre() { return nombre != null ? nombre : sku; }
    public int getUnidadesVendidas() { return unidadesVendidas; }
    public double getTotalRecaudado() { return totalRecaudado; }
    public double getGananciaEmpresa() { return gananciaEmpresa; }
    public double getGananciaVendedor() { return gananciaVendedor; }
    public int getVecesEnTickets() { return vecesEnTickets; }
}
