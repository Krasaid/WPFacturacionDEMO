package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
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
            this.tieneCambiosLocales = publico == null || hayCambios(preparacion, publico);
        }
    }

    /**
     * Compara la preparacion local con lo publicado: textos, conectores, disponibilidad, destacado, orden y
     * fotos (misma cantidad, mismas fotos segun el mapa idLocal -> URL y mismo orden con la principal primero).
     * Una foto local sin URL publicada, o un archivo viejo sin mapa, cuentan como cambios.
     */
    static boolean hayCambios(CatalogoPreparacion preparacion, ProductoPublico publico) {
        CatalogoFormularioBorrador form = preparacion.getFormulario();
        if (!Objects.equals(form.getTexto("nombre").trim(), publico.getNombre())) return true;
        if (!Objects.equals(form.getTexto("categoria"), publico.getCategoria())) return true;
        if (!Objects.equals(form.getTexto("marca").trim(), publico.getMarca())) return true;
        if (!Objects.equals(form.getTexto("disponibilidad"), publico.getDisponibilidad())) return true;
        if (form.isDestacado() != publico.isDestacado()) return true;
        if (orden(form.getTexto("orden")) != publico.getOrden()) return true;
        List<String> conectoresPublicos = publico.getConectores() == null
                ? Collections.emptyList() : publico.getConectores();
        if (!form.getConectores().equals(conectoresPublicos)) return true;

        Map<String, String> urls = preparacion.getFotosPublicadas();
        List<String> locales = new ArrayList<>();
        for (CatalogoFotoPreparacion foto : preparacion.getFotosEnOrdenDePublicacion()) {
            String url = urls.get(foto.getId());
            if (url == null) return true;
            locales.add(url);
        }
        return !locales.equals(galeriaPublicada(publico));
    }

    private static List<String> galeriaPublicada(ProductoPublico publico) {
        List<String> galeria = new ArrayList<>();
        for (String url : publico.getImagenes()) if (url != null && !url.isEmpty()) galeria.add(url);
        if (galeria.isEmpty() && publico.getImagen() != null && !publico.getImagen().isEmpty()) {
            galeria.add(publico.getImagen());
        }
        return galeria;
    }

    /** Mismo criterio que CatalogoPublicador al escribir "orden". */
    private static double orden(String texto) {
        try { return Double.parseDouble(texto.replace(',', '.')); }
        catch (NumberFormatException e) { return 0.0; }
    }

    public FilaCatalogo getFilaRemota() { return filaRemota; }
    public CatalogoPreparacion getPreparacion() { return preparacion; }
    public Exception getErrorLocal() { return errorLocal; }
    public EstadoLocal getEstadoLocal() { return estadoLocal; }
    public boolean hasCambiosLocales() { return tieneCambiosLocales; }
    
    public int getNumeroFotos() { return preparacion != null ? preparacion.getFotos().size() : 0; }
    public String getFotoPrincipal() { return preparacion != null ? preparacion.getPrincipal() : null; }
}
