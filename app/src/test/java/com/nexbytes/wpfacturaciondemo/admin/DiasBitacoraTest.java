package com.nexbytes.wpfacturaciondemo.admin;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;

import org.junit.Test;

import java.util.Calendar;
import java.util.Date;
import java.util.TimeZone;

public class DiasBitacoraTest {

    private static final TimeZone SV = TimeZone.getTimeZone("America/El_Salvador");

    private static Date fecha(int anio, int mes, int dia, int hora, int minuto) {
        Calendar c = Calendar.getInstance(SV);
        c.clear();
        c.set(anio, mes - 1, dia, hora, minuto);
        return c.getTime();
    }

    private static String etiqueta(Date fecha, Date ahora) {
        return DiasBitacora.etiqueta(fecha, ahora, SV, "Hoy", "Ayer");
    }

    @Test
    public void hoyAyerYDiaConNombre() {
        Date ahora = fecha(2026, 11, 10, 9, 0);
        assertEquals("Hoy", etiqueta(fecha(2026, 11, 10, 0, 1), ahora));
        assertEquals("Ayer", etiqueta(fecha(2026, 11, 9, 23, 59), ahora));
        assertEquals("jueves 5 de noviembre", etiqueta(fecha(2026, 11, 5, 15, 30), ahora));
    }

    @Test
    public void ayerAlCambiarDeAnio() {
        Date ahora = fecha(2027, 1, 1, 8, 0);
        assertEquals("Ayer", etiqueta(fecha(2026, 12, 31, 20, 0), ahora));
        assertEquals("miércoles 30 de diciembre de 2026", etiqueta(fecha(2026, 12, 30, 20, 0), ahora));
    }

    @Test
    public void diaSeparaPorMedianoche() {
        assertEquals(DiasBitacora.dia(fecha(2026, 11, 6, 0, 0), SV), DiasBitacora.dia(fecha(2026, 11, 6, 23, 59), SV));
        assertNotEquals(DiasBitacora.dia(fecha(2026, 11, 6, 23, 59), SV), DiasBitacora.dia(fecha(2026, 11, 7, 0, 0), SV));
        assertEquals(-1, DiasBitacora.dia(null, SV));
    }

    @Test
    public void hora() {
        assertEquals("09:05", DiasBitacora.hora(fecha(2026, 11, 6, 9, 5), SV));
        assertEquals("", DiasBitacora.hora(null, SV));
    }
}
