package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.Objects;

/** Union local por ID exacto; disponibilidad no determina el estado editorial. */
public final class FilaCatalogo {
    public enum Estado {
        SIN_PREPARAR,
        PREPARADO,
        PUBLICADO,
        NO_VERIFICABLE
    }

    private final ProductoMaestroCatalogo maestro;
    private final ProductoPublico publico;
    private final boolean verificado;

    /**
     * verificado=false representa incertidumbre, incluso si hay datos locales.
     * publico=null con verificado=true representa una ausencia verificada.
     */
    public FilaCatalogo(ProductoMaestroCatalogo maestro, ProductoPublico publico,
                       boolean verificado) {
        this.maestro = Objects.requireNonNull(maestro, "El maestro es requerido");
        if (publico != null && !Objects.equals(maestro.getId(), publico.getId())) {
            throw new IllegalArgumentException("Los IDs del maestro y del publico deben coincidir literalmente");
        }
        this.publico = publico;
        this.verificado = verificado;
    }

    public static FilaCatalogo noVerificable(ProductoMaestroCatalogo maestro) {
        return new FilaCatalogo(maestro, null, false);
    }

    public ProductoMaestroCatalogo getMaestro() { return maestro; }
    public ProductoPublico getPublico() { return publico; }
    public boolean isVerificado() { return verificado; }

    public Estado getEstado() {
        if (!verificado) return Estado.NO_VERIFICABLE;
        if (publico == null) return Estado.SIN_PREPARAR;
        return publico.isActivo() ? Estado.PUBLICADO : Estado.PREPARADO;
    }
}
