package com.nexbytes.wpfacturaciondemo.inventario;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/**
 * Encuentra productos de inventario_maestro que parecen el mismo creado dos veces.
 * La normalización es solo para comparar: nunca se guarda ni cambia un ID o un nombre.
 * Sin tipos de Firestore ni de Android, para probarla en la JVM.
 */
public final class DetectorDuplicados {

    /** Palabras más cortas no se tocan ("usb", "led", "pie"): quitarles letras crea choques. */
    private static final int LARGO_MINIMO_RAIZ = 4;

    private DetectorDuplicados() {}

    public static final class Grupo<T> {
        private final List<T> productos;
        private final boolean posible;

        Grupo(List<T> productos, boolean posible) {
            this.productos = productos;
            this.posible = posible;
        }

        public List<T> getProductos() { return productos; }

        /** true: nombres casi iguales (una letra de diferencia). false: mismo nombre comparable. */
        public boolean isPosible() { return posible; }
    }

    /**
     * Nombre para comparar: sin tildes, minúsculas, sin signos, espacios colapsados y cada
     * palabra sin plural simple. "Audífonos  Siaowe!" y "audifono siaowe" dan lo mismo.
     */
    public static String comparable(String nombre) {
        if (nombre == null) return "";
        String limpio = Normalizer.normalize(nombre, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("[^\\p{L}\\p{Nd}]+", " ")
                .trim();
        if (limpio.isEmpty()) return "";

        StringBuilder sb = new StringBuilder();
        for (String palabra : limpio.split(" ")) {
            if (sb.length() > 0) sb.append(' ');
            sb.append(raiz(palabra));
        }
        return sb.toString();
    }

    /**
     * Plural simple: quita la "s" final y, si queda una "e" final tras consonante, también la quita
     * (cables → cable → cabl, cable → cabl; cargadores → cargador). Las palabras con dígitos
     * no se tocan ("15w", "18").
     */
    static String raiz(String palabra) {
        if (palabra.length() < LARGO_MINIMO_RAIZ || tieneDigito(palabra)) return palabra;
        String r = palabra;
        if (r.endsWith("s")) r = r.substring(0, r.length() - 1);
        if (r.length() >= LARGO_MINIMO_RAIZ && r.endsWith("e") && !esVocal(r.charAt(r.length() - 2))) {
            r = r.substring(0, r.length() - 1);
        }
        return r;
    }

    /**
     * Misma secuencia de palabras con una sola palabra distinta por una sola letra (cambiada,
     * agregada o quitada). La palabra distinta debe ser solo letras y de al menos 4: así
     * "Foco 15 Watts" y "Foco 18 Watts" no se marcan.
     */
    public static boolean posibleMismo(String comparableA, String comparableB) {
        if (comparableA.isEmpty() || comparableB.isEmpty() || comparableA.equals(comparableB)) return false;
        String[] a = comparableA.split(" ");
        String[] b = comparableB.split(" ");
        if (a.length != b.length) return false;

        int distintas = 0;
        int indice = -1;
        for (int i = 0; i < a.length; i++) {
            if (!a[i].equals(b[i])) {
                distintas++;
                indice = i;
            }
        }
        if (distintas != 1) return false;

        String pa = a[indice], pb = b[indice];
        if (tieneDigito(pa) || tieneDigito(pb)) return false;
        if (Math.min(pa.length(), pb.length()) < LARGO_MINIMO_RAIZ) return false;
        return distanciaUno(pa, pb);
    }

    /**
     * Grupos de dos o más productos que parecen el mismo. Un par marcado como "no son el mismo"
     * (el id del otro está en noDuplicadoDe de cualquiera de los dos) no se une; si eso deja a un
     * producto solo, desaparece de la revisión.
     */
    public static <T> List<Grupo<T>> agrupar(List<T> productos,
                                             Function<T, String> id,
                                             Function<T, String> nombre,
                                             Function<T, Collection<String>> noDuplicadoDe) {
        int n = productos.size();
        String[] claves = new String[n];
        for (int i = 0; i < n; i++) claves[i] = comparable(nombre.apply(productos.get(i)));

        int[] padre = new int[n];
        for (int i = 0; i < n; i++) padre[i] = i;

        for (int i = 0; i < n; i++) {
            if (claves[i].isEmpty()) continue;
            for (int j = i + 1; j < n; j++) {
                if (claves[j].isEmpty()) continue;
                boolean parecidos = claves[i].equals(claves[j]) || posibleMismo(claves[i], claves[j]);
                if (parecidos && !excluidos(productos.get(i), productos.get(j), id, noDuplicadoDe)) {
                    unir(padre, i, j);
                }
            }
        }

        Map<Integer, List<Integer>> componentes = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            componentes.computeIfAbsent(raizDe(padre, i), k -> new ArrayList<>()).add(i);
        }

        List<Grupo<T>> grupos = new ArrayList<>();
        for (List<Integer> indices : componentes.values()) {
            if (indices.size() < 2) continue;
            List<T> miembros = new ArrayList<>();
            boolean posible = false;
            for (int i : indices) {
                miembros.add(productos.get(i));
                if (!claves[i].equals(claves[indices.get(0)])) posible = true;
            }
            grupos.add(new Grupo<>(Collections.unmodifiableList(miembros), posible));
        }
        return grupos;
    }

    /**
     * Productos existentes que parecen el mismo que un nombre nuevo (mismo nombre comparable o una
     * letra de diferencia), en el orden recibido. Se usa antes de crear un producto.
     */
    public static <T> List<T> parecidos(String nombreNuevo, List<T> productos, Function<T, String> nombre) {
        List<T> resultado = new ArrayList<>();
        String clave = comparable(nombreNuevo);
        if (clave.isEmpty()) return resultado;
        for (T p : productos) {
            String otra = comparable(nombre.apply(p));
            if (otra.isEmpty()) continue;
            if (otra.equals(clave) || posibleMismo(clave, otra)) resultado.add(p);
        }
        return resultado;
    }

    /**
     * Grupos marcados como "no son el mismo": productos unidos por sus marcas no_duplicado_de
     * (en cualquiera de los dos sentidos). Las marcas hacia ids que no están en la lista (por
     * ejemplo, productos inactivos) se ignoran.
     */
    public static <T> List<Grupo<T>> agruparDescartados(List<T> productos,
                                                        Function<T, String> id,
                                                        Function<T, Collection<String>> noDuplicadoDe) {
        int n = productos.size();
        Map<String, Integer> indicePorId = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) indicePorId.put(id.apply(productos.get(i)), i);

        int[] padre = new int[n];
        for (int i = 0; i < n; i++) padre[i] = i;
        for (int i = 0; i < n; i++) {
            Collection<String> marcados = noDuplicadoDe.apply(productos.get(i));
            if (marcados == null) continue;
            for (String otro : marcados) {
                Integer j = indicePorId.get(otro);
                if (j != null && j != i) unir(padre, i, j);
            }
        }

        Map<Integer, List<T>> componentes = new LinkedHashMap<>();
        for (int i = 0; i < n; i++) {
            componentes.computeIfAbsent(raizDe(padre, i), k -> new ArrayList<>()).add(productos.get(i));
        }
        List<Grupo<T>> grupos = new ArrayList<>();
        for (List<T> miembros : componentes.values()) {
            if (miembros.size() >= 2) grupos.add(new Grupo<>(Collections.unmodifiableList(miembros), false));
        }
        return grupos;
    }

    /**
     * Índice del producto sugerido para quedarse: el de más ventas; si empatan, el de más stock
     * total (bodega + carritos); si siguen empatados, el primero.
     */
    public static int indiceQueSeQueda(long[] ventas, long[] stockTotal) {
        int mejor = 0;
        for (int i = 1; i < ventas.length; i++) {
            if (ventas[i] > ventas[mejor]
                    || (ventas[i] == ventas[mejor] && stockTotal[i] > stockTotal[mejor])) {
                mejor = i;
            }
        }
        return mejor;
    }

    private static <T> boolean excluidos(T a, T b, Function<T, String> id, Function<T, Collection<String>> noDuplicadoDe) {
        Collection<String> deA = noDuplicadoDe.apply(a);
        Collection<String> deB = noDuplicadoDe.apply(b);
        return (deA != null && deA.contains(id.apply(b))) || (deB != null && deB.contains(id.apply(a)));
    }

    private static boolean distanciaUno(String a, String b) {
        if (Math.abs(a.length() - b.length()) > 1) return false;
        int i = 0, j = 0, cambios = 0;
        while (i < a.length() && j < b.length()) {
            if (a.charAt(i) == b.charAt(j)) {
                i++;
                j++;
                continue;
            }
            if (++cambios > 1) return false;
            if (a.length() > b.length()) i++;
            else if (b.length() > a.length()) j++;
            else { i++; j++; }
        }
        cambios += (a.length() - i) + (b.length() - j);
        return cambios == 1;
    }

    private static boolean tieneDigito(String s) {
        for (int i = 0; i < s.length(); i++) if (Character.isDigit(s.charAt(i))) return true;
        return false;
    }

    private static boolean esVocal(char c) {
        return "aeiou".indexOf(c) >= 0;
    }

    private static int raizDe(int[] padre, int i) {
        while (padre[i] != i) {
            padre[i] = padre[padre[i]];
            i = padre[i];
        }
        return i;
    }

    private static void unir(int[] padre, int a, int b) {
        int ra = raizDe(padre, a), rb = raizDe(padre, b);
        if (ra != rb) padre[Math.max(ra, rb)] = Math.min(ra, rb);
    }
}
