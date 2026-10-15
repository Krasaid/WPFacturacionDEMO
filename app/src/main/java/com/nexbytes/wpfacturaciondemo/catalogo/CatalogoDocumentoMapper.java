package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Coleccion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Mapeo explicito de documentos persistidos; no crea valores predeterminados. */
public final class CatalogoDocumentoMapper {
    private static final Set<String> CAMPOS_PUBLICOS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "nombre", "busqueda", "categoria", "marca", "conectores", "imagen", "imagenes",
            "disponibilidad", "destacado", "activo", "orden", "actualizado")));

    private CatalogoDocumentoMapper() { }

    public static ProductoMaestroCatalogo mapearMaestro(Documento documento) throws DocumentoInvalidoException {
        Coleccion coleccion = Coleccion.INVENTARIO_MAESTRO;
        Set<String> campos = estructura(documento, coleccion);
        String nombre = obtener(documento, campos, "nombre", String.class, coleccion);
        boolean activo = obtener(documento, campos, "activo", Boolean.class, coleccion);
        ProductoMaestroCatalogo modelo = new ProductoMaestroCatalogo(documento.getId(), nombre, activo);
        validar(documento, coleccion, CatalogoValidador.validarProductoMaestro(modelo));
        return modelo;
    }

    public static ProductoPublico mapearPublico(Documento documento) throws DocumentoInvalidoException {
        Coleccion coleccion = Coleccion.CATALOGO_PUBLICO;
        Set<String> campos = estructura(documento, coleccion);
        if (!CAMPOS_PUBLICOS.containsAll(campos)) {
            throw invalido(documento, coleccion, "estructura: contiene campos ajenos al esquema publico");
        }
        String nombre = obtener(documento, campos, "nombre", String.class, coleccion);
        String busqueda = obtener(documento, campos, "busqueda", String.class, coleccion);
        String categoria = obtener(documento, campos, "categoria", String.class, coleccion);
        String marca = obtener(documento, campos, "marca", String.class, coleccion);
        List<?> lista = obtener(documento, campos, "conectores", List.class, coleccion);
        List<String> conectores = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            if (!(lista.get(i) instanceof String)) {
                throw invalido(documento, coleccion, "conectores[" + i + "]: debe ser string");
            }
            conectores.add((String) lista.get(i));
        }
        String imagen = obtener(documento, campos, "imagen", String.class, coleccion);
        List<String> imagenesLista = new ArrayList<>();
        if (campos.contains("imagenes")) {
            List<?> crudas = obtener(documento, campos, "imagenes", List.class, coleccion);
            for (int i = 0; i < crudas.size(); i++) {
                if (!(crudas.get(i) instanceof String)) {
                    throw invalido(documento, coleccion, "imagenes[" + i + "]: debe ser string");
                }
                imagenesLista.add((String) crudas.get(i));
            }
        }
        if (imagenesLista.isEmpty()) imagenesLista.add(imagen);
        String disponibilidad = obtener(documento, campos, "disponibilidad", String.class, coleccion);
        boolean destacado = obtener(documento, campos, "destacado", Boolean.class, coleccion);
        boolean activo = obtener(documento, campos, "activo", Boolean.class, coleccion);
        Number numero = obtener(documento, campos, "orden", Number.class, coleccion);
        Timestamp actualizado = obtener(documento, campos, "actualizado", Timestamp.class, coleccion);
        ProductoPublico modelo = new ProductoPublico(documento.getId(), nombre, busqueda, categoria, marca,
                conectores, imagen, imagenesLista, disponibilidad, destacado, activo,
                numero.doubleValue(), actualizado);
        validar(documento, coleccion, CatalogoValidador.validarProductoPublico(modelo));
        return modelo;
    }

    private static Set<String> estructura(Documento documento, Coleccion coleccion) throws DocumentoInvalidoException {
        if (documento == null || documento.getId() == null || documento.getId().isEmpty()) {
            throw invalido(documento, coleccion, "id: documento sin identidad valida");
        }
        Set<String> campos = documento.getCampos();
        if (campos == null) throw invalido(documento, coleccion, "estructura: campos no disponibles");
        return campos;
    }

    private static <T> T obtener(Documento documento, Set<String> campos, String campo,
                                 Class<T> tipo, Coleccion coleccion) throws DocumentoInvalidoException {
        if (!campos.contains(campo)) throw invalido(documento, coleccion, campo + ": campo ausente");
        Object valor = documento.get(campo);
        if (!tipo.isInstance(valor)) throw invalido(documento, coleccion, campo + ": tipo incompatible o null");
        return tipo.cast(valor);
    }

    private static void validar(Documento documento, Coleccion coleccion, List<String> errores)
            throws DocumentoInvalidoException {
        if (!errores.isEmpty()) throw new DocumentoInvalidoException(coleccion, documento.getId(), errores);
    }

    private static DocumentoInvalidoException invalido(Documento documento, Coleccion coleccion, String error) {
        return new DocumentoInvalidoException(coleccion, documento == null ? null : documento.getId(),
                Collections.singletonList(error));
    }

    public static final class DocumentoInvalidoException extends Exception {
        private final Coleccion coleccion;
        private final String id;
        private final List<String> errores;

        public DocumentoInvalidoException(Coleccion coleccion, String id, List<String> errores) {
            super(coleccion.getRuta() + "/" + id + ": " + String.join("; ", errores));
            this.coleccion = coleccion;
            this.id = id;
            this.errores = Collections.unmodifiableList(new ArrayList<>(errores));
        }

        public Coleccion getColeccion() { return coleccion; }
        public String getId() { return id; }
        public List<String> getErrores() { return errores; }
    }
}
