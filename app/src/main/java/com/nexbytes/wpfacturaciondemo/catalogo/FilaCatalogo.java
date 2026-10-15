package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/** Union local por ID exacto; disponibilidad no determina el estado editorial. */
public final class FilaCatalogo {
    public enum Estado {
        SIN_PREPARAR,
        PREPARADO,
        PUBLICADO,
        /** catalogo_publico/{id} existe pero es invalido; republicar desde la app lo corrige. */
        CON_ERROR,
        NO_VERIFICABLE
    }

    private final ProductoMaestroCatalogo maestro;
    private final ProductoPublico publico;
    private final boolean verificado;
    private final List<String> errores;

    /**
     * verificado=false representa incertidumbre, incluso si hay datos locales.
     * publico=null con verificado=true representa una ausencia verificada.
     */
    public FilaCatalogo(ProductoMaestroCatalogo maestro, ProductoPublico publico,
                       boolean verificado) {
        this(maestro, publico, verificado, null);
    }

    /** errores no vacio: el documento publico es invalido (publico debe ser null). */
    public FilaCatalogo(ProductoMaestroCatalogo maestro, ProductoPublico publico,
                       boolean verificado, List<String> errores) {
        this.maestro = Objects.requireNonNull(maestro, "El maestro es requerido");
        if (publico != null && !Objects.equals(maestro.getId(), publico.getId())) {
            throw new IllegalArgumentException("Los IDs del maestro y del publico deben coincidir literalmente");
        }
        this.publico = publico;
        this.verificado = verificado;
        this.errores = errores == null ? Collections.emptyList()
                : Collections.unmodifiableList(new ArrayList<>(errores));
        if (publico != null && !this.errores.isEmpty()) {
            throw new IllegalArgumentException("Una fila con errores no puede tener publicacion valida");
        }
    }

    public static FilaCatalogo noVerificable(ProductoMaestroCatalogo maestro) {
        return new FilaCatalogo(maestro, null, false);
    }

    public ProductoMaestroCatalogo getMaestro() { return maestro; }
    public ProductoPublico getPublico() { return publico; }
    public boolean isVerificado() { return verificado; }
    public List<String> getErrores() { return errores; }

    public Estado getEstado() {
        if (!verificado) return Estado.NO_VERIFICABLE;
        if (!errores.isEmpty()) return Estado.CON_ERROR;
        if (publico == null) return Estado.SIN_PREPARAR;
        return publico.isActivo() ? Estado.PUBLICADO : Estado.PREPARADO;
    }
}
