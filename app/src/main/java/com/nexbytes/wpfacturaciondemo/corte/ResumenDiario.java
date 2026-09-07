package com.nexbytes.wpfacturaciondemo.corte;

public class ResumenDiario {
    private double totalVendido;
    private double gananciaEmpresa;
    private double gananciaVendedor;
    private int cantidadVentas;

    // getters/setters
    public double getTotalVendido() { return totalVendido; }
    public void setTotalVendido(double v) { this.totalVendido = v; }
    public double getGananciaEmpresa() { return gananciaEmpresa; }
    public void setGananciaEmpresa(double v) { this.gananciaEmpresa = v; }
    public double getGananciaVendedor() { return gananciaVendedor; }
    public void setGananciaVendedor(double v) { this.gananciaVendedor = v; }
    public int getCantidadVentas() { return cantidadVentas; }
    public void setCantidadVentas(int v) { this.cantidadVentas = v; }
}