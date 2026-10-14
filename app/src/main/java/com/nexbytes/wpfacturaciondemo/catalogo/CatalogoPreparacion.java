package com.nexbytes.wpfacturaciondemo.catalogo;

import java.io.Serializable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/** Agregado exclusivamente local, separado del contrato de once campos publicos. */
public final class CatalogoPreparacion implements Serializable {
    private static final long serialVersionUID = 1L;
    private final String uid;
    private final CatalogoFormularioBorrador formulario;
    private final List<CatalogoFotoPreparacion> fotos = new ArrayList<>();
    /** Foto local (hash) -> URL publicada, en el orden de publicacion (portada primero). Puede ser null al deserializar versiones viejas. */
    private LinkedHashMap<String, String> publicadas = new LinkedHashMap<>();
    private String principal, seleccionToken, sustitucion;
    private long modificado;

    public CatalogoPreparacion(String uid, CatalogoFormularioBorrador formulario) {
        if (uid == null || uid.isEmpty() || formulario == null
                || !CatalogoFormularioLectura.idValido(formulario.getId())) {
            throw new IllegalArgumentException("Identidad local invalida");
        }
        this.uid = uid;
        this.formulario = formulario.copiar();
    }
    public String getUid() { return uid; }
    public String getId() { return formulario.getId(); }
    public CatalogoFormularioBorrador getFormulario() { return formulario; }
    public List<CatalogoFotoPreparacion> getFotos() { return Collections.unmodifiableList(new ArrayList<>(fotos)); }
    public String getPrincipal() { return principal; }
    public long getModificado() { return modificado; }
    public void setModificado(long valor) { modificado = valor; }
    public String getSeleccionToken() { return seleccionToken; }
    public String getSustitucion() { return sustitucion; }
    public void iniciarSeleccion(String token, String sustituir) {
        if (token == null || token.isEmpty() || (sustituir != null && !contiene(sustituir))) {
            throw new IllegalArgumentException("Seleccion invalida");
        }
        seleccionToken = token;
        sustitucion = sustituir;
    }
    public void terminarSeleccion() { seleccionToken = null; sustitucion = null; }
    /** Orden en que se publican las fotos: principal primero y despues el orden de la pantalla. */
    public List<CatalogoFotoPreparacion> getFotosEnOrdenDePublicacion() {
        List<CatalogoFotoPreparacion> orden = new ArrayList<>();
        for (CatalogoFotoPreparacion foto : fotos) {
            if (foto.getId().equals(principal)) orden.add(0, foto);
            else orden.add(foto);
        }
        return orden;
    }
    /** idFotoLocal -> URL publicada con la ultima publicacion exitosa, en orden de publicacion. Vacio si no se conoce. */
    public Map<String, String> getFotosPublicadas() {
        return publicadas == null ? Collections.emptyMap()
                : Collections.unmodifiableMap(new LinkedHashMap<>(publicadas));
    }
    /** Orden publicado de las fotos locales (portada primero). */
    public List<String> getOrdenPublicado() {
        return publicadas == null ? Collections.emptyList() : new ArrayList<>(publicadas.keySet());
    }
    public void registrarPublicacion(Map<String, String> fotosPublicadas) {
        publicadas = new LinkedHashMap<>(Objects.requireNonNull(fotosPublicadas));
    }
    public boolean contiene(String foto) { return fotos.stream().anyMatch(f -> f.getId().equals(foto)); }
    public void agregar(CatalogoFotoPreparacion foto) {
        Objects.requireNonNull(foto);
        if (contiene(foto.getId())) return;
        if (fotos.size() >= 3) throw new IllegalArgumentException("Maximo tres fotografias");
        fotos.add(foto);
        if (principal == null) principal = foto.getId();
    }
    public void elegirPrincipal(String foto) {
        if (!contiene(foto)) throw new IllegalArgumentException("Principal inexistente");
        principal = foto;
    }
    public void eliminar(String foto) {
        fotos.removeIf(f -> f.getId().equals(foto));
        if (Objects.equals(principal, foto)) principal = fotos.isEmpty() ? null : fotos.get(0).getId();
    }
    public void sustituir(String anterior, CatalogoFotoPreparacion nueva) {
        if (!contiene(anterior)) throw new IllegalArgumentException("Foto inexistente");
        if (anterior.equals(nueva.getId())) return;
        if (contiene(nueva.getId())) throw new IllegalArgumentException("Foto duplicada");
        for (int i = 0; i < fotos.size(); i++) {
            if (fotos.get(i).getId().equals(anterior)) { fotos.set(i, nueva); break; }
        }
        if (anterior.equals(principal)) principal = nueva.getId();
    }
    public CatalogoPreparacion copiar() {
        CatalogoPreparacion copia = new CatalogoPreparacion(uid, formulario);
        copia.fotos.addAll(fotos);
        copia.publicadas = publicadas == null ? new LinkedHashMap<>() : new LinkedHashMap<>(publicadas);
        copia.principal = principal;
        copia.modificado = modificado;
        copia.seleccionToken = seleccionToken;
        copia.sustitucion = sustitucion;
        return copia;
    }
}
