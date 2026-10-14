package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.LinkedHashSet;
import java.util.List;

/** Aplica un resultado completo sobre una copia; un fallo conserva la preparacion anterior. */
public final class CatalogoSeleccionFotos {
    private CatalogoSeleccionFotos() { }
    public static CatalogoPreparacion aplicar(CatalogoPreparacion base, List<CatalogoFotoPreparacion> nuevas) {
        CatalogoPreparacion copia = base.copiar();
        List<CatalogoFotoPreparacion> unicas = new java.util.ArrayList<>(new LinkedHashSet<>(nuevas));
        if (base.getSustitucion() != null) {
            if (unicas.size() != 1) throw new IllegalArgumentException("Selecciona una fotografia para sustituir");
            copia.sustituir(base.getSustitucion(), unicas.get(0));
        } else {
            for (CatalogoFotoPreparacion foto : unicas) copia.agregar(foto);
        }
        copia.terminarSeleccion();
        return copia;
    }
}
