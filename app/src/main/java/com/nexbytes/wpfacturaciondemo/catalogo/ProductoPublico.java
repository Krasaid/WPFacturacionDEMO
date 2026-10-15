package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.Exclude;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Datos publicos locales; no realiza lecturas, escrituras ni genera timestamps. */
public final class ProductoPublico {
    private final String id;
    private final String nombre;
    private final String busqueda;
    private final String categoria;
    private final String marca;
    private final List<String> conectores;
    private final String imagen;
    private final List<String> imagenes;
    private final String disponibilidad;
    private final boolean destacado;
    private final boolean activo;
    private final double orden;
    private final Timestamp actualizado;

    /** Delega usando la portada como unica imagen. */
    public ProductoPublico(String id, String nombre, String busqueda, String categoria,
                           String marca, List<String> conectores, String imagen,
                           String disponibilidad, boolean destacado, boolean activo,
                           double orden, Timestamp actualizado) {
        this(id, nombre, busqueda, categoria, marca, conectores, imagen,
                imagen == null ? null : Collections.singletonList(imagen),
                disponibilidad, destacado, activo, orden, actualizado);
    }

    public ProductoPublico(String id, String nombre, String busqueda, String categoria,
                           String marca, List<String> conectores, String imagen,
                           List<String> imagenes, String disponibilidad, boolean destacado,
                           boolean activo, double orden, Timestamp actualizado) {
        this.id = id;
        this.nombre = nombre;
        this.busqueda = busqueda;
        this.categoria = categoria;
        this.marca = marca;
        this.conectores = conectores == null ? null
                : Collections.unmodifiableList(new ArrayList<>(conectores));
        this.imagen = imagen;
        this.imagenes = imagenes == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(imagenes));
        this.disponibilidad = disponibilidad;
        this.destacado = destacado;
        this.activo = activo;
        this.orden = orden;
        this.actualizado = actualizado;
    }

    /** Metadato local; se excluye de una eventual serializacion de propiedades. */
    @Exclude
    public String getId() { return id; }
    public String getNombre() { return nombre; }
    public String getBusqueda() { return busqueda; }
    public String getCategoria() { return categoria; }
    public String getMarca() { return marca; }
    public List<String> getConectores() { return conectores; }
    public String getImagen() { return imagen; }
    public List<String> getImagenes() { return imagenes; }
    public String getDisponibilidad() { return disponibilidad; }
    public boolean isDestacado() { return destacado; }
    public boolean isActivo() { return activo; }
    public double getOrden() { return orden; }
    public Timestamp getActualizado() { return actualizado; }
}
