package com.nexbytes.wpfacturaciondemo.admin;

import androidx.annotation.Nullable;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

/**
 * Encabezados de día de la pestaña Movimientos: "Hoy", "Ayer", "jueves 6 de noviembre" (con el año
 * si no es el actual). Puro: sin Context, se prueba en la JVM; los textos "Hoy" y "Ayer" vienen de
 * strings.xml.
 */
final class DiasBitacora {

    private static final Locale ES = new Locale("es");

    private DiasBitacora() {}

    /** Clave del día de {@code fecha} (año * 1000 + día del año); -1 sin fecha. */
    static int dia(@Nullable Date fecha, TimeZone zona) {
        if (fecha == null) return -1;
        Calendar c = Calendar.getInstance(zona, ES);
        c.setTime(fecha);
        return c.get(Calendar.YEAR) * 1000 + c.get(Calendar.DAY_OF_YEAR);
    }

    static String etiqueta(Date fecha, Date ahora, TimeZone zona, String hoy, String ayer) {
        int d = dia(fecha, zona);
        if (d == dia(ahora, zona)) return hoy;
        Calendar c = Calendar.getInstance(zona, ES);
        c.setTime(ahora);
        c.add(Calendar.DAY_OF_YEAR, -1);
        if (d == dia(c.getTime(), zona)) return ayer;
        Calendar f = Calendar.getInstance(zona, ES);
        f.setTime(fecha);
        c.setTime(ahora);
        boolean mismoAnio = f.get(Calendar.YEAR) == c.get(Calendar.YEAR);
        SimpleDateFormat formato = new SimpleDateFormat(
                mismoAnio ? "EEEE d 'de' MMMM" : "EEEE d 'de' MMMM 'de' yyyy", ES);
        formato.setTimeZone(zona);
        return formato.format(fecha);
    }

    static String hora(@Nullable Date fecha, TimeZone zona) {
        if (fecha == null) return "";
        SimpleDateFormat formato = new SimpleDateFormat("HH:mm", ES);
        formato.setTimeZone(zona);
        return formato.format(fecha);
    }
}
