package com.nexbytes.wpfacturaciondemo.inventario;

import java.util.HashSet;
import java.util.Set;
import java.util.function.Function;

/**
 * Sigue fusionado_en hasta el producto que se quedó. Si A se fusionó con B y B con C, el destino
 * de A es C. Sin tipos de Firestore, para probarla en la JVM.
 */
public final class CadenaFusion {

    private CadenaFusion() {}

    /**
     * @param fusionadoEn id con el que se fusionó cada producto, o null si no fue fusionado
     *                    (un producto reactivado ya no tiene fusionado_en)
     * @return el último id de la cadena; si hubiera un ciclo (no debería), el último antes de repetir
     */
    public static String destino(String id, Function<String, String> fusionadoEn) {
        if (id == null) return null;
        Set<String> vistos = new HashSet<>();
        String actual = id;
        while (vistos.add(actual)) {
            String siguiente = fusionadoEn.apply(actual);
            if (siguiente == null || siguiente.isEmpty() || vistos.contains(siguiente)) return actual;
            actual = siguiente;
        }
        return actual;
    }
}
