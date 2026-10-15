package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Estado editable de UI, serializable solo para recreacion. No es un documento Firestore. */
public final class CatalogoFormularioBorrador implements Serializable {
    private static final long serialVersionUID = 1L;
    private final String id;
    private final boolean activo;
    private final FilaCatalogo.Estado estadoEditorial;
    private final Long actualizadoSegundos;
    private final int actualizadoNanos;
    private final Map<String, String> textos = new LinkedHashMap<>();
    private final Map<String, String> textosIniciales;
    private final List<String> conectores = new ArrayList<>();
    private final List<String> conectoresIniciales;
    private final List<String> imagenesIniciales;
    private final List<String> imagenes = new ArrayList<>(); // galeria publicada vigente (no editable por texto)
    private boolean destacado;
    private final boolean destacadoInicial;

    public static CatalogoFormularioBorrador desde(FilaCatalogo fila) {
        if (!fila.isVerificado()) throw new IllegalArgumentException("La lectura debe estar verificada");
        ProductoPublico publico = fila.getPublico();
        if (publico == null) {
            publico = new ProductoPublico(fila.getMaestro().getId(), fila.getMaestro().getNombre(), "", "", "",
                    Collections.emptyList(), "", "disponible", false, false, 0.0, null);
        }
        return new CatalogoFormularioBorrador(publico, fila.getEstado());
    }

    private CatalogoFormularioBorrador(ProductoPublico publico, FilaCatalogo.Estado estado) {
        id = publico.getId();
        activo = publico.isActivo();
        estadoEditorial = estado;
        Timestamp actualizado = publico.getActualizado();
        actualizadoSegundos = actualizado == null ? null : actualizado.getSeconds();
        actualizadoNanos = actualizado == null ? 0 : actualizado.getNanoseconds();
        textos.put("nombre", publico.getNombre());
        textos.put("busqueda", publico.getBusqueda());
        textos.put("categoria", publico.getCategoria());
        textos.put("marca", publico.getMarca());
        textos.put("imagen", publico.getImagen());
        textos.put("disponibilidad", publico.getDisponibilidad());
        textos.put("orden", Double.toString(publico.getOrden()));
        textosIniciales = new LinkedHashMap<>(textos);
        conectores.addAll(publico.getConectores());
        conectoresIniciales = new ArrayList<>(conectores);
        imagenesIniciales = new ArrayList<>(publico.getImagenes());
        imagenes.addAll(imagenesIniciales);
        destacado = destacadoInicial = publico.isDestacado();
    }

    /** Copia independiente para trabajo en segundo plano, sin compartir el formulario mutable. */
    public CatalogoFormularioBorrador copiar() {
        CatalogoFormularioBorrador copia = new CatalogoFormularioBorrador(original(), estadoEditorial);
        copia.textos.putAll(textos);
        copia.conectores.clear();
        copia.conectores.addAll(conectores);
        copia.destacado = destacado;
        copia.imagenes.clear();
        copia.imagenes.addAll(imagenes);
        return copia;
    }

    /** Linea base de lectura; nunca contiene archivos privados ni cambios locales. */
    public ProductoPublico original() {
        return new ProductoPublico(id, textosIniciales.get("nombre"), textosIniciales.get("busqueda"),
                textosIniciales.get("categoria"), textosIniciales.get("marca"), conectoresIniciales,
                textosIniciales.get("imagen"), imagenesIniciales, textosIniciales.get("disponibilidad"), destacadoInicial,
                activo, Double.parseDouble(textosIniciales.get("orden")), getActualizado());
    }

    /** Restaura una linea base local sin fingir una lectura nueva del servidor. */
    static CatalogoFormularioBorrador restaurar(ProductoPublico original, FilaCatalogo.Estado estado) {
        return new CatalogoFormularioBorrador(original, estado);
    }

    public String getId() { return id; }
    public boolean isActivo() { return activo; }
    public FilaCatalogo.Estado getEstadoEditorial() { return estadoEditorial; }
    public Timestamp getActualizado() {
        return actualizadoSegundos == null ? null : new Timestamp(actualizadoSegundos, actualizadoNanos);
    }
    public String getTexto(String campo) {
        if (!textos.containsKey(campo)) throw new IllegalArgumentException("Campo no editable");
        return textos.get(campo);
    }
    public void editarTexto(String campo, String valor) {
        if (!textos.containsKey(campo)) throw new IllegalArgumentException("Campo no editable");
        textos.put(campo, Objects.requireNonNull(valor));
    }
    /** URLs de la galeria publicada vigente; se actualiza tras publicar para limpiar fotos obsoletas. */
    public List<String> getImagenes() { return Collections.unmodifiableList(new ArrayList<>(imagenes)); }
    public void establecerImagenes(List<String> urls) { imagenes.clear(); imagenes.addAll(urls); }
    public boolean isDestacado() { return destacado; }
    public void editarDestacado(boolean valor) { destacado = valor; }
    public List<String> getConectores() { return Collections.unmodifiableList(new ArrayList<>(conectores)); }
    public void agregarConector(String conector) {
        List<String> candidatos = new ArrayList<>(conectores);
        candidatos.add(conector);
        ProductoPublico prueba = modelo(candidatos);
        for (String error : CatalogoValidador.validarProductoPublico(prueba)) {
            if (error.startsWith("conectores")) throw new IllegalArgumentException(error);
        }
        conectores.add(conector);
    }
    public void quitarConector(int indice) { conectores.remove(indice); }
    public boolean tieneCambios() {
        return !textos.equals(textosIniciales) || !conectores.equals(conectoresIniciales)
                || destacado != destacadoInicial;
    }
    public List<String> validar() {
        List<String> errores = new ArrayList<>(CatalogoValidador.validarProductoPublico(modelo(conectores)));
        if (!CatalogoImagenReferencia.esValida(getTexto("imagen"))) {
            errores.add("imagen: debe ser una ruta publica o URL HTTPS");
        }
        return Collections.unmodifiableList(errores);
    }
    /** Solo conversion local para validar; no genera request.time ni escribe el modelo. */
    private ProductoPublico modelo(List<String> lista) {
        double orden;
        try { orden = Double.parseDouble(getTexto("orden").replace(',', '.')); }
        catch (NumberFormatException e) { orden = Double.NaN; }
        return new ProductoPublico(id, getTexto("nombre"), getTexto("busqueda"), getTexto("categoria"),
                getTexto("marca"), lista, getTexto("imagen"), getTexto("disponibilidad"), destacado, activo,
                orden, getActualizado());
    }
}
