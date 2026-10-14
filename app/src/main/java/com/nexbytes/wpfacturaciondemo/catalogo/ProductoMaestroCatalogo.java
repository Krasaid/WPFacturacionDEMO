package com.nexbytes.wpfacturaciondemo.catalogo;

/** Proyeccion local minima del maestro. El ID se conserva literalmente. */
public final class ProductoMaestroCatalogo {
    private final String id;
    private final String nombre;
    private final boolean activo;

    public ProductoMaestroCatalogo(String id, String nombre, boolean activo) {
        this.id = id;
        this.nombre = nombre;
        this.activo = activo;
    }

    public String getId() { return id; }
    public String getNombre() { return nombre; }
    public boolean isActivo() { return activo; }
}
