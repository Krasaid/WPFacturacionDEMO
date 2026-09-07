package com.nexbytes.wpfacturaciondemo.util;

import com.google.firebase.Timestamp;

import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.Locale;

public class FechaUtils {
    public static Timestamp[] rangoDeHoy() {
        Calendar inicio = Calendar.getInstance();
        inicio.set(Calendar.HOUR_OF_DAY, 0);
        inicio.set(Calendar.MINUTE, 0);
        inicio.set(Calendar.SECOND, 0);
        inicio.set(Calendar.MILLISECOND, 0);

        Calendar fin = (Calendar) inicio.clone();
        fin.add(Calendar.DAY_OF_MONTH, 1);

        return new Timestamp[]{ new Timestamp(inicio.getTime()), new Timestamp(fin.getTime()) };
    }

    public static String formatearHora(Date fecha) {
        if (fecha == null) return "";
        SimpleDateFormat sdf = new SimpleDateFormat("h:mm a", new Locale("es", "SV"));
        return sdf.format(fecha);
    }

    public static String fechaHoyISO() {
        return new SimpleDateFormat("yyyy-MM-dd", Locale.US).format(new Date());
    }
}