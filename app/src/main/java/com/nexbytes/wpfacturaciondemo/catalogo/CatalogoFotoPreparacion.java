package com.nexbytes.wpfacturaciondemo.catalogo;

import java.io.Serializable;
import java.util.Objects;

/** Identidad por SHA-256 del archivo privado; no es una URL ni un campo publico. */
public final class CatalogoFotoPreparacion implements Serializable {
    private static final long serialVersionUID = 1L;
    private final String id;
    public CatalogoFotoPreparacion(String id) {
        if (id == null || !id.matches("[a-f0-9]{64}")) throw new IllegalArgumentException("Foto invalida");
        this.id = id;
    }
    public String getId() { return id; }
    public String getArchivo() { return id + ".foto"; }
    @Override public boolean equals(Object o) {
        return o instanceof CatalogoFotoPreparacion && id.equals(((CatalogoFotoPreparacion) o).id);
    }
    @Override public int hashCode() { return Objects.hash(id); }
}
