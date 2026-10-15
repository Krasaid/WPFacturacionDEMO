package com.nexbytes.wpfacturaciondemo.catalogo;

import java.net.URI;
import java.net.URISyntaxException;

/** Valida solo la referencia textual; no comprueba alojamiento ni descarga imagenes. */
public final class CatalogoImagenReferencia {
    private CatalogoImagenReferencia() { }
    public static boolean esValida(String referencia) {
        if (referencia == null) return false;
        if (referencia.isEmpty()) return true; // Campo opcional durante la preparacion local.
        if (referencia.startsWith("//") || referencia.contains("\\")) return false;
        try {
            URI uri = new URI(referencia);
            if (uri.getScheme() != null) {
                return "https".equalsIgnoreCase(uri.getScheme()) && uri.getHost() != null
                        && !uri.getHost().isEmpty() && uri.getUserInfo() == null;
            }
            String ruta = uri.getPath();
            if (ruta == null || ruta.isEmpty()) return false;
            for (String segmento : ruta.split("/")) {
                if ("..".equals(segmento) || ".".equals(segmento)) return false;
            }
            return true;
        } catch (URISyntaxException e) { return false; }
    }
}
