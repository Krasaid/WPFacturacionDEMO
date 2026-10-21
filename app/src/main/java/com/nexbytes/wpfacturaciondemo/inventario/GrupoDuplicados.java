package com.nexbytes.wpfacturaciondemo.inventario;

import java.util.Collections;
import java.util.List;

/** Productos que parecen el mismo, con el sugerido para quedarse. */
public class GrupoDuplicados {

    private final List<FichaDuplicado> fichas;
    private final boolean posible;
    private final int indiceSugerido;

    public GrupoDuplicados(List<FichaDuplicado> fichas, boolean posible, int indiceSugerido) {
        this.fichas = Collections.unmodifiableList(fichas);
        this.posible = posible;
        this.indiceSugerido = indiceSugerido;
    }

    public List<FichaDuplicado> getFichas() { return fichas; }

    /** true: nombres con una letra de diferencia; false: mismo nombre comparable. */
    public boolean isPosible() { return posible; }

    public int getIndiceSugerido() { return indiceSugerido; }

    /** Identifica el grupo entre recargas (ids de sus productos en orden). */
    public String getClave() {
        StringBuilder sb = new StringBuilder();
        for (FichaDuplicado f : fichas) sb.append(f.getProducto().getSku()).append('|');
        return sb.toString();
    }
}
