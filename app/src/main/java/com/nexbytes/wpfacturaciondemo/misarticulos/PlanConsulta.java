package com.nexbytes.wpfacturaciondemo.misarticulos;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;

/**
 * Qué días (o meses) hay que pedir al servidor y cuáles salen de la caché local.
 * Una venta solo se anula el mismo día, así que un día pasado ya no cambia: se puede guardar.
 * Hoy (y el mes en curso) siempre se piden al servidor. Fechas en America/El_Salvador.
 */
public final class PlanConsulta {

    private PlanConsulta() {}

    /** Rango [desde, hasta) de días seguidos que se piden con una sola consulta. */
    public static final class Rango {
        private final LocalDate desde;
        private final LocalDate hasta;

        Rango(LocalDate desde, LocalDate hasta) {
            this.desde = desde;
            this.hasta = hasta;
        }

        public LocalDate getDesde() { return desde; }
        /** Exclusivo. */
        public LocalDate getHasta() { return hasta; }

        public List<String> getFechas() {
            List<String> fechas = new ArrayList<>();
            for (LocalDate d = desde; d.isBefore(hasta); d = d.plusDays(1)) fechas.add(d.toString());
            return fechas;
        }
    }

    /** Días del período [desde, hasta) que ya existen: del pasado hasta hoy, sin días futuros. */
    public static List<LocalDate> dias(LocalDate desde, LocalDate hasta, LocalDate hoy) {
        List<LocalDate> dias = new ArrayList<>();
        for (LocalDate d = desde; d.isBefore(hasta) && !d.isAfter(hoy); d = d.plusDays(1)) dias.add(d);
        return dias;
    }

    /** Un día se puede guardar en la caché cuando ya terminó. */
    public static boolean diaCerrado(LocalDate dia, LocalDate hoy) {
        return dia.isBefore(hoy);
    }

    /**
     * Días que faltan, en rangos seguidos: los cerrados que no están en la caché, y hoy siempre.
     * Ejemplo: del 1 al 10 con el 1-3 y el 6 guardados y hoy = 10 → [4, 6) y [7, 11).
     */
    public static List<Rango> rangosAConsultar(List<LocalDate> dias, LocalDate hoy, Set<String> diasGuardados) {
        List<Rango> rangos = new ArrayList<>();
        LocalDate inicio = null;
        LocalDate anterior = null;
        for (LocalDate d : dias) {
            boolean falta = !diaCerrado(d, hoy) || !diasGuardados.contains(d.toString());
            boolean seguido = anterior != null && d.equals(anterior.plusDays(1));
            if (falta && inicio != null && !seguido) {
                rangos.add(new Rango(inicio, anterior.plusDays(1)));
                inicio = null;
            }
            if (falta && inicio == null) inicio = d;
            if (!falta && inicio != null) {
                rangos.add(new Rango(inicio, d));
                inicio = null;
            }
            anterior = d;
        }
        if (inicio != null) rangos.add(new Rango(inicio, anterior.plusDays(1)));
        return rangos;
    }

    /** Meses del año que ya existen (hasta el mes en curso). */
    public static List<YearMonth> meses(int anio, YearMonth actual) {
        if (anio > actual.getYear()) return Collections.emptyList();
        List<YearMonth> meses = new ArrayList<>();
        for (int m = 1; m <= 12; m++) {
            YearMonth ym = YearMonth.of(anio, m);
            if (ym.isAfter(actual)) break;
            meses.add(ym);
        }
        return meses;
    }

    /** Un mes se puede guardar cuando ya terminó (el último día ya no admite anulaciones). */
    public static boolean mesCerrado(YearMonth mes, YearMonth actual) {
        return mes.isBefore(actual);
    }

    /** Meses que hay que pedir: los cerrados que no están en la caché, y el mes en curso siempre. */
    public static List<YearMonth> mesesAConsultar(List<YearMonth> meses, YearMonth actual, Set<String> mesesGuardados) {
        List<YearMonth> faltan = new ArrayList<>();
        for (YearMonth m : meses) {
            if (!mesCerrado(m, actual) || !mesesGuardados.contains(m.toString())) faltan.add(m);
        }
        return faltan;
    }
}
