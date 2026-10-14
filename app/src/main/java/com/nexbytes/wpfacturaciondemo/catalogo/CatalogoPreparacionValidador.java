package com.nexbytes.wpfacturaciondemo.catalogo;

import java.util.HashSet;
import java.util.Set;

/** Validez local: no valida URLs, orden ni documentos Firestore. Un borrador puede estar incompleto. */
public final class CatalogoPreparacionValidador {
    public enum Estado { BORRADOR, PREPARADO }
    private CatalogoPreparacionValidador() { }
    public static Estado estado(CatalogoPreparacion p, Set<String> fotosPrivadasValidas) {
        CatalogoFormularioBorrador f = p.getFormulario();
        Set<String> ids = new HashSet<>();
        for (CatalogoFotoPreparacion foto : p.getFotos()) ids.add(foto.getId());
        boolean correcto = texto(f.getTexto("nombre")) && texto(f.getTexto("categoria"))
                && ("disponible".equals(f.getTexto("disponibilidad")) || "agotado".equals(f.getTexto("disponibilidad")))
                && !ids.isEmpty() && ids.size() <= 3 && ids.size() == p.getFotos().size()
                && ids.contains(p.getPrincipal()) && fotosPrivadasValidas.containsAll(ids);
        return correcto ? Estado.PREPARADO : Estado.BORRADOR;
    }
    private static boolean texto(String valor) {
        return valor != null && valor.codePoints().anyMatch(c -> !Character.isWhitespace(c) && !Character.isSpaceChar(c));
    }
}
