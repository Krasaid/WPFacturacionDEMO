package com.nexbytes.wpfacturaciondemo.misarticulos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Texto del corte de artículos para la impresora térmica: 32 columnas por línea.
 * Por producto: nombre (cortado si no cabe), vendido y queda; si los números caben, también
 * recibido y devuelto. Las filas que no cuadran empiezan con "!".
 * Sin tipos de Android, para probarla en la JVM.
 */
public final class TextoCorteImpreso {

    public static final int COLUMNAS = 32;
    /** Cada número ocupa 4 columnas (espacio + hasta 3 dígitos en la tabla completa). */
    private static final int ANCHO_NUMERO = 4;
    private static final int MAXIMO_TABLA_COMPLETA = 999;

    private TextoCorteImpreso() {}

    public static final class Documento {
        private final List<String> titulo;
        private final List<String> lineas;

        Documento(List<String> titulo, List<String> lineas) {
            this.titulo = Collections.unmodifiableList(titulo);
            this.lineas = Collections.unmodifiableList(lineas);
        }

        /** Centradas y en negrita. */
        public List<String> getTitulo() { return titulo; }
        /** Alineadas a la izquierda. */
        public List<String> getLineas() { return lineas; }
    }

    /**
     * @param fecha    ya formateada (dd/MM/yyyy)
     * @param textos   textos fijos (vienen de strings.xml)
     */
    public static Documento armar(CorteArticulos.Corte corte, String fecha, String vendedor, String carrito,
                                  Textos textos) {
        List<String> titulo = new ArrayList<>();
        titulo.add(recortar(textos.titulo, COLUMNAS));
        titulo.add(recortar(fecha, COLUMNAS));

        List<String> lineas = new ArrayList<>();
        lineas.add(recortar(textos.vendedor + ": " + (vendedor != null ? vendedor : ""), COLUMNAS));
        lineas.add(recortar(textos.carrito + ": " + (carrito != null ? carrito : ""), COLUMNAS));
        lineas.add(separador());

        boolean completa = usaTablaCompleta(corte);
        if (completa) {
            lineas.add(filaCompleta(' ', textos.producto, textos.recibido, textos.devuelto, textos.vendido, textos.queda));
        } else {
            lineas.add(filaCompacta(' ', textos.producto, textos.vendido, textos.queda));
        }
        lineas.add(separador());

        for (CorteArticulos.Fila f : corte.getFilas()) {
            char marca = !corte.isSinMovimientos() && !f.cuadra() ? '!' : ' ';
            String queda = f.getQueda() != null ? String.valueOf(f.getQueda()) : "-";
            if (completa) {
                lineas.add(filaCompleta(marca, f.getNombre(), String.valueOf(f.getRecibido()),
                        String.valueOf(f.getDevuelto()), String.valueOf(f.getVendido()), queda));
            } else {
                lineas.add(filaCompacta(marca, f.getNombre(), String.valueOf(f.getVendido()), queda));
            }
        }
        lineas.add(separador());

        lineas.add(recortar(String.format(Locale.US, "%s: %d", textos.totalVendido, corte.getVendido()), COLUMNAS));
        if (corte.hayVentasDeOtros()) {
            long porTi = 0, porOtros = 0;
            for (CorteArticulos.Fila f : corte.getFilas()) {
                porTi += f.getVendidoPorTi();
                porOtros += f.getVendidoPorOtros();
            }
            lineas.add(recortar(String.format(Locale.US, "  %s: %d", textos.porTi, porTi), COLUMNAS));
            lineas.add(recortar(String.format(Locale.US, "  %s: %d", textos.porOtros, porOtros), COLUMNAS));
        }
        lineas.add(recortar(String.format(Locale.US, "%s: %d", textos.totalQueda, corte.getQueda()), COLUMNAS));

        if (corte.isSinMovimientos()) {
            lineas.add("");
            lineas.addAll(envolver(textos.notaSinMovimientos, COLUMNAS));
        }
        int noCuadran = corte.isSinMovimientos() ? 0 : corte.getFilasQueNoCuadran();
        if (noCuadran > 0) {
            lineas.add("");
            lineas.addAll(envolver(String.format(Locale.US, textos.pieNoCuadran, noCuadran), COLUMNAS));
            lineas.addAll(envolver(textos.leyendaMarca, COLUMNAS));
        }
        return new Documento(titulo, lineas);
    }

    /** Recibido y devuelto solo si hay movimientos y todos los números caben en 3 dígitos. */
    static boolean usaTablaCompleta(CorteArticulos.Corte corte) {
        if (corte.isSinMovimientos()) return false;
        for (CorteArticulos.Fila f : corte.getFilas()) {
            long queda = f.getQueda() != null ? f.getQueda() : 0;
            if (Math.max(Math.max(f.getRecibido(), f.getDevuelto()), Math.max(f.getVendido(), queda)) > MAXIMO_TABLA_COMPLETA
                    || queda < 0) {
                return false;
            }
        }
        return true;
    }

    /** Textos fijos del corte impreso (de strings.xml). */
    public static final class Textos {
        final String titulo, vendedor, carrito, producto, recibido, devuelto, vendido, queda;
        final String totalVendido, totalQueda, porTi, porOtros, notaSinMovimientos, pieNoCuadran, leyendaMarca;

        /**
         * @param pieNoCuadran con un %d para la cantidad de productos
         */
        public Textos(String titulo, String vendedor, String carrito, String producto, String recibido,
                      String devuelto, String vendido, String queda, String totalVendido, String totalQueda,
                      String porTi, String porOtros, String notaSinMovimientos, String pieNoCuadran,
                      String leyendaMarca) {
            this.titulo = titulo;
            this.vendedor = vendedor;
            this.carrito = carrito;
            this.producto = producto;
            this.recibido = recibido;
            this.devuelto = devuelto;
            this.vendido = vendido;
            this.queda = queda;
            this.totalVendido = totalVendido;
            this.totalQueda = totalQueda;
            this.porTi = porTi;
            this.porOtros = porOtros;
            this.notaSinMovimientos = notaSinMovimientos;
            this.pieNoCuadran = pieNoCuadran;
            this.leyendaMarca = leyendaMarca;
        }
    }

    // ------------------------------------------------------------------ formato

    private static String filaCompleta(char marca, String nombre, String a, String b, String c, String d) {
        int anchoNombre = COLUMNAS - 1 - 4 * ANCHO_NUMERO;
        return marca + rellenar(recortar(nombre, anchoNombre), anchoNombre)
                + numero(a) + numero(b) + numero(c) + numero(d);
    }

    private static String filaCompacta(char marca, String nombre, String vendido, String queda) {
        int anchoNombre = COLUMNAS - 1 - 2 * (ANCHO_NUMERO + 1);
        return marca + rellenar(recortar(nombre, anchoNombre), anchoNombre)
                + alinearDerecha(vendido, ANCHO_NUMERO + 1) + alinearDerecha(queda, ANCHO_NUMERO + 1);
    }

    private static String numero(String valor) {
        return alinearDerecha(valor, ANCHO_NUMERO);
    }

    private static String alinearDerecha(String valor, int ancho) {
        String v = recortar(valor, ancho - 1);
        StringBuilder sb = new StringBuilder();
        for (int i = v.length(); i < ancho; i++) sb.append(' ');
        return sb.append(v).toString();
    }

    private static String rellenar(String texto, int ancho) {
        StringBuilder sb = new StringBuilder(texto);
        while (sb.length() < ancho) sb.append(' ');
        return sb.toString();
    }

    static String recortar(String texto, int ancho) {
        if (texto == null) return "";
        return texto.length() <= ancho ? texto : texto.substring(0, ancho);
    }

    private static String separador() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < COLUMNAS; i++) sb.append('-');
        return sb.toString();
    }

    /** Parte un texto en líneas de hasta {@code ancho} columnas, por palabras. */
    static List<String> envolver(String texto, int ancho) {
        List<String> lineas = new ArrayList<>();
        StringBuilder actual = new StringBuilder();
        for (String palabra : texto.trim().split("\\s+")) {
            while (palabra.length() > ancho) {
                if (actual.length() > 0) {
                    lineas.add(actual.toString());
                    actual.setLength(0);
                }
                lineas.add(palabra.substring(0, ancho));
                palabra = palabra.substring(ancho);
            }
            if (actual.length() == 0) {
                actual.append(palabra);
            } else if (actual.length() + 1 + palabra.length() <= ancho) {
                actual.append(' ').append(palabra);
            } else {
                lineas.add(actual.toString());
                actual.setLength(0);
                actual.append(palabra);
            }
        }
        if (actual.length() > 0) lineas.add(actual.toString());
        return lineas;
    }
}
