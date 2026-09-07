package com.nexbytes.wpfacturaciondemo.vendedor;

public class ItemTicket {
    private final String productoId;
    private final String nombreProducto;
    private final double precioBaseCongelado;
    private double precioVentaUnitario;
    private int cantidad;
    private boolean precioValido;

    private long descuentoMax;
    private int descuentoAplicado;
    private double precioConDescuento;

    public ItemTicket(String productoId, String nombreProducto, double precioBaseCongelado, int cantidad, long descuentoMax) {
        this.productoId = productoId;
        this.nombreProducto = nombreProducto;
        this.precioBaseCongelado = precioBaseCongelado;
        this.cantidad = cantidad;
        this.precioVentaUnitario = precioBaseCongelado;
        this.descuentoMax = descuentoMax;
        this.descuentoAplicado = 0;
        this.precioConDescuento = precioBaseCongelado;
        this.precioValido = true;
    }

    public ItemTicket(String productoId, String nombreProducto, double precioBaseCongelado, int cantidad) {
        this(productoId, nombreProducto, precioBaseCongelado, cantidad, 0);
    }

    public String getProductoId() { return productoId; }
    public String getNombreProducto() { return nombreProducto; }
    public double getPrecioBaseCongelado() { return precioBaseCongelado; }
    public double getPrecioVentaUnitario() { return precioVentaUnitario; }
    public int getCantidad() { return cantidad; }
    public boolean isPrecioValido() { return precioValido; }
    public long getDescuentoMax() { return descuentoMax; }
    public int getDescuentoAplicado() { return descuentoAplicado; }

    public void setDescuentoAplicado(int porcentaje) {
        this.descuentoAplicado = Math.min(porcentaje, (int) descuentoMax);
        recalcular();
    }

    private void recalcular() {
        double precioTeorico = precioVentaUnitario * (1 - descuentoAplicado / 100.0);
        this.precioConDescuento = Math.max(precioTeorico, precioBaseCongelado);
    }

    public int getDescuentoEfectivo() {
        if (precioVentaUnitario <= 0 || descuentoAplicado == 0) return 0;
        double descontado = precioVentaUnitario - precioConDescuento;
        return (int) Math.round((descontado / precioVentaUnitario) * 100);
    }

    public boolean fueRecortado() {
        return descuentoAplicado > 0 && getDescuentoEfectivo() < descuentoAplicado;
    }

    public double getPrecioFinal() {
        return descuentoAplicado > 0 ? precioConDescuento : precioVentaUnitario;
    }

    public void setPrecioVentaUnitario(double precio) {
        this.precioVentaUnitario = precio;
        recalcular();
    }

    public void setPrecioValido(boolean valido) { this.precioValido = valido; }
    public void setCantidad(int cantidad) { this.cantidad = cantidad; }

    public double getSubtotal() {
        return getPrecioFinal() * cantidad;
    }
}