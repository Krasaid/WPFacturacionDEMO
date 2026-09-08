package com.nexbytes.wpfacturaciondemo.util;

import com.google.firebase.Timestamp;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;
import java.util.TimeZone;

public class FechaUtils {

    public static final TimeZone ZONA_SV = TimeZone.getTimeZone("America/El_Salvador");

    public static Timestamp[] rangoDeHoy() {
        Calendar inicio = Calendar.getInstance(ZONA_SV);
        inicio.set(Calendar.HOUR_OF_DAY, 0);
        inicio.set(Calendar.MINUTE, 0);
        inicio.set(Calendar.SECOND, 0);
        inicio.set(Calendar.MILLISECOND, 0);

        Calendar fin = (Calendar) inicio.clone();
        fin.add(Calendar.DAY_OF_MONTH, 1);

        return new Timestamp[]{ new Timestamp(inicio.getTime()), new Timestamp(fin.getTime()) };
    }

    public static Date[] rangoDia(int anio, int mes, int dia) {
        Calendar c = Calendar.getInstance(ZONA_SV);
        c.set(anio, mes, dia, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        Date inicio = c.getTime();
        c.add(Calendar.DAY_OF_MONTH, 1);
        return new Date[]{ inicio, c.getTime() };
    }

    public static Date[] rangoMes(int anio, int mes) {
        Calendar c = Calendar.getInstance(ZONA_SV);
        c.set(anio, mes, 1, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        Date inicio = c.getTime();
        c.add(Calendar.MONTH, 1);
        return new Date[]{ inicio, c.getTime() };
    }

    public static Date[] rangoAnio(int anio) {
        Calendar c = Calendar.getInstance(ZONA_SV);
        c.set(anio, Calendar.JANUARY, 1, 0, 0, 0);
        c.set(Calendar.MILLISECOND, 0);
        Date inicio = c.getTime();
        c.add(Calendar.YEAR, 1);
        return new Date[]{ inicio, c.getTime() };
    }

    private static String formatearISO(Calendar c) {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setTimeZone(ZONA_SV);
        return sdf.format(c.getTime());
    }

    /** Devuelve [desde, hasta) en formato yyyy-MM-dd. */
    public static String[] rangoTextoDia(int anio, int mes, int dia) {
        Calendar c = Calendar.getInstance(ZONA_SV);
        c.set(anio, mes, dia, 0, 0, 0);
        String desde = formatearISO(c);
        c.add(Calendar.DAY_OF_MONTH, 1);
        return new String[]{ desde, formatearISO(c) };
    }

    public static String[] rangoTextoMes(int anio, int mes) {
        Calendar c = Calendar.getInstance(ZONA_SV);
        c.set(anio, mes, 1, 0, 0, 0);
        String desde = formatearISO(c);
        c.add(Calendar.MONTH, 1);
        return new String[]{ desde, formatearISO(c) };
    }

    public static String[] rangoTextoAnio(int anio) {
        Calendar c = Calendar.getInstance(ZONA_SV);
        c.set(anio, Calendar.JANUARY, 1, 0, 0, 0);
        String desde = formatearISO(c);
        c.add(Calendar.YEAR, 1);
        return new String[]{ desde, formatearISO(c) };
    }

    public static String etiquetaDia(Calendar c) {
        SimpleDateFormat sdf = new SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale.forLanguageTag("es-SV"));
        sdf.setTimeZone(ZONA_SV);
        return sdf.format(c.getTime());
    }

    public static String etiquetaMes(Calendar c) {
        SimpleDateFormat sdf = new SimpleDateFormat("MMMM 'de' yyyy", Locale.forLanguageTag("es-SV"));
        sdf.setTimeZone(ZONA_SV);
        return sdf.format(c.getTime());
    }

    public static String formatearHora(Date fecha) {
        if (fecha == null) return "";
        SimpleDateFormat sdf = new SimpleDateFormat("h:mm a", Locale.forLanguageTag("es-SV"));
        sdf.setTimeZone(ZONA_SV);
        return sdf.format(fecha);
    }

    public static String fechaHoyISO() {
        SimpleDateFormat sdf = new SimpleDateFormat("yyyy-MM-dd", Locale.US);
        sdf.setTimeZone(ZONA_SV);
        return sdf.format(new Date());
    }
}
