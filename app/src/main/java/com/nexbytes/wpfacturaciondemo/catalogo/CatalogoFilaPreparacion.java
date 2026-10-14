package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.Objects;

/** Proyeccion combinada de datos publicos remotos y preparacion privada local. */
public final class CatalogoFilaPreparacion {
    public enum EstadoLocal {
        SIN_GUARDAR,
        BORRADOR,
        LISTO,
        ERROR_LOCAL
    }

    private final FilaCatalogo filaRemota;
    private final CatalogoPreparacion preparacion;
    private final Exception errorLocal;
    private final EstadoLocal estadoLocal;
    private final boolean tieneCambiosLocales;

    public CatalogoFilaPreparacion(FilaCatalogo filaRemota, CatalogoPreparacion preparacion, Exception errorLocal) {
        this.filaRemota = Objects.requireNonNull(filaRemota, "La fila remota es requerida");
        this.preparacion = preparacion;
        this.errorLocal = errorLocal;

        if (errorLocal != null) {
            this.estadoLocal = EstadoLocal.ERROR_LOCAL;
            this.tieneCambiosLocales = false;
        } else if (preparacion == null) {
            this.estadoLocal = EstadoLocal.SIN_GUARDAR;
            this.tieneCambiosLocales = false;
        } else {
            CatalogoFormularioBorrador form = preparacion.getFormulario();
            boolean nombreValido = form.getTexto("nombre") != null && !form.getTexto("nombre").trim().isEmpty();
            boolean categoriaValida = form.getTexto("categoria") != null && !form.getTexto("categoria").trim().isEmpty();
            boolean fotosValidas = !preparacion.getFotos().isEmpty() && preparacion.getPrincipal() != null;
            
            if (nombreValido && categoriaValida && fotosValidas) {
                this.estadoLocal = EstadoLocal.LISTO;
            } else {
                this.estadoLocal = EstadoLocal.BORRADOR;
            }

            ProductoPublico publico = filaRemota.getPublico();
            if (publico == null) {
                this.tieneCambiosLocales = true;
            } else {
                boolean nombreDistinto = !Objects.equals(form.getTexto("nombre"), publico.getNombre());
                boolean categoriaDistinta = !Objects.equals(form.getTexto("categoria"), publico.getCategoria());
                boolean marcaDistinta = !Objects.equals(form.getTexto("marca"), publico.getMarca());
                boolean disponibilidadDistinta = !Objects.equals(form.getTexto("disponibilidad"), publico.getDisponibilidad());
                boolean destacadoDistinto = form.isDestacado() != publico.isDestacado();
                
                // Nota: Las fotografias publicadas pueden no estar disponibles localmente si se inicio desde 0,
                // la comparacion de fotos requeriria descargar/hashear remotas o confiar en un timestamp, 
                // lo que es costoso. Se asume cambio si hay fotos preparadas pero las variables de arriba son iguales.
                // En este caso nos limitamos a comparar los campos textuales/booleanos para simplificar,
                // como dicta el requerimiento de "comparacion fiable con una linea base conocida".
                this.tieneCambiosLocales = nombreDistinto || categoriaDistinta || marcaDistinta || disponibilidadDistinta || destacadoDistinto;
            }
        }
    }

    public FilaCatalogo getFilaRemota() { return filaRemota; }
    public CatalogoPreparacion getPreparacion() { return preparacion; }
    public Exception getErrorLocal() { return errorLocal; }
    public EstadoLocal getEstadoLocal() { return estadoLocal; }
    public boolean hasCambiosLocales() { return tieneCambiosLocales; }
    
    public int getNumeroFotos() { return preparacion != null ? preparacion.getFotos().size() : 0; }
    public String getFotoPrincipal() { return preparacion != null ? preparacion.getPrincipal() : null; }
}
