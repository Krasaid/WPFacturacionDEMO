package com.nexbytes.wpfacturaciondemo.corte;

import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

public class ResumenVendedor {
    private String vendedorId;
    private String nombre;
    private double totalVendido;
    private double gananciaEmpresa;
    private double gananciaVendedor;
    private int cantidadVentas;

    public ResumenVendedor(String vendedorId, String nombre) {
        this.vendedorId = vendedorId;
        this.nombre = nombre;
    }

    public void acumular(Venta v) {
        acumular(v.getTotalTicket(), v.getGananciaEmpresaTotal(), v.getGananciaVendedorTotal());
    }

    public void acumular(double total, double gananciaEmpresa, double gananciaVendedor) {
        this.totalVendido += total;
        this.gananciaEmpresa += gananciaEmpresa;
        this.gananciaVendedor += gananciaVendedor;
        this.cantidadVentas++;
    }

    public String getVendedorId() { return vendedorId; }
    public String getNombre() { return nombre != null ? nombre : "Sin nombre"; }
    public double getTotalVendido() { return totalVendido; }
    public double getGananciaEmpresa() { return gananciaEmpresa; }
    public double getGananciaVendedor() { return gananciaVendedor; }
    public int getCantidadVentas() { return cantidadVentas; }

    public double getTicketPromedio() {
        return cantidadVentas == 0 ? 0 : totalVendido / cantidadVentas;
    }
}
