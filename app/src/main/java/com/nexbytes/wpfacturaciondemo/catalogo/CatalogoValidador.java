package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Validacion local sin transformar datos, acceder a Firebase o generar fechas. */
public final class CatalogoValidador {
    private CatalogoValidador() { }

    /** Una lista vacia indica un modelo local valido. */
    public static List<String> validarProductoMaestro(ProductoMaestroCatalogo producto) {
        List<String> errores = new ArrayList<>();
        if (producto == null) {
            errores.add("producto: es requerido");
        } else {
            validarId(producto.getId(), errores);
            if (!tieneTexto(producto.getNombre())) errores.add("nombre: es requerido");
        }
        return Collections.unmodifiableList(errores);
    }

    /** actualizado puede ser null; activo no depende de disponibilidad. */
    public static List<String> validarProductoPublico(ProductoPublico producto) {
        List<String> errores = new ArrayList<>();
        if (producto == null) {
            errores.add("producto: es requerido");
            return Collections.unmodifiableList(errores);
        }

        validarId(producto.getId(), errores);
        if (!tieneTexto(producto.getNombre())) errores.add("nombre: es requerido");
        if (producto.getBusqueda() == null) errores.add("busqueda: no puede ser null");
        if (!tieneTexto(producto.getCategoria())) errores.add("categoria: es requerida");
        if (producto.getMarca() == null) errores.add("marca: no puede ser null");

        List<String> conectores = producto.getConectores();
        if (conectores == null) {
            errores.add("conectores: la lista no puede ser null");
        } else {
            for (int i = 0; i < conectores.size(); i++) {
                Object conector = conectores.get(i);
                if (!(conector instanceof String) || !tieneTexto((String) conector)) {
                    errores.add("conectores[" + i + "]: debe contener texto");
                }
            }
        }

        if (producto.getImagen() == null) errores.add("imagen: no puede ser null");
        if (!"disponible".equals(producto.getDisponibilidad())
                && !"agotado".equals(producto.getDisponibilidad())) {
            errores.add("disponibilidad: debe ser disponible o agotado");
        }
        if (!Double.isFinite(producto.getOrden())) errores.add("orden: debe ser finito");

        return Collections.unmodifiableList(errores);
    }

    private static void validarId(String id, List<String> errores) {
        // No recortar, normalizar ni interpretar numericamente el ID.
        if (id == null || id.isEmpty()) errores.add("id: es requerido");
    }

    private static boolean tieneTexto(String valor) {
        if (valor == null) return false;
        for (int i = 0; i < valor.length();) {
            int punto = valor.codePointAt(i);
            if (!Character.isWhitespace(punto) && !Character.isSpaceChar(punto)) return true;
            i += Character.charCount(punto);
        }
        return false;
    }
}
