package com.nexbytes.wpfacturaciondemo.inventario;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Calendar;
import java.util.Date;

public class FiltroBitacoraTest {

    private static final Date AHORA = new Date(1_800_000_000_000L);

    private static RegistroBitacora mov(String carrito, String sku, String tipo, long antes, long despues,
                                        String uid, Date fecha) {
        return new RegistroBitacora("id", carrito, sku, null, tipo, Math.abs(despues - antes), antes, despues,
                uid, null, null, fecha, 2L, "2.0.0", false, null, null);
    }

    private static FiltroBitacora filtro(String sku, FiltroBitacora.Lugar lugar, String carrito, String uid,
                                         FiltroBitacora.Tipo tipo, boolean bajas) {
        return new FiltroBitacora(sku, lugar, carrito, uid, tipo, new Date(0), null, bajas);
    }

    @Test
    public void porDefectoSonHoyYLosSeisDiasAnteriores() {
        FiltroBitacora f = FiltroBitacora.porDefecto(AHORA);
        Calendar c = Calendar.getInstance();
        c.setTime(f.desde);
        assertEquals(0, c.get(Calendar.HOUR_OF_DAY));
        assertEquals(FiltroBitacora.inicioDelDia(AHORA, -6), f.desde);
        assertNull(f.hasta);
        assertTrue(f.acepta(mov("c1", "A", "VENTA", 3, 2, "u", AHORA)));
        assertFalse(f.acepta(mov("c1", "A", "VENTA", 3, 2, "u", FiltroBitacora.inicioDelDia(AHORA, -7))));
    }

    @Test
    public void hastaExcluyeElLimite() {
        Date limite = FiltroBitacora.inicioDelDia(AHORA, 0);
        FiltroBitacora f = new FiltroBitacora(null, FiltroBitacora.Lugar.TODOS, null, null, null,
                new Date(0), limite, false);
        assertFalse(f.acepta(mov(null, "A", "AGREGAR", 0, 5, "u", limite)));
        assertTrue(f.acepta(mov(null, "A", "AGREGAR", 0, 5, "u", new Date(limite.getTime() - 1))));
    }

    @Test
    public void lugarProductoUsuarioYTipo() {
        RegistroBitacora bodega = mov(null, "A", "ENVIO", 10, 7, "admin", AHORA);
        RegistroBitacora carrito = mov("c1", "A", "ENVIO", 0, 3, "admin", AHORA);
        RegistroBitacora venta = mov("c2", "B", "VENTA", 3, 2, "vend", AHORA);

        FiltroBitacora soloBodega = filtro(null, FiltroBitacora.Lugar.BODEGA, null, null, null, false);
        assertTrue(soloBodega.acepta(bodega));
        assertFalse(soloBodega.acepta(carrito));

        FiltroBitacora c1 = filtro(null, FiltroBitacora.Lugar.CARRITO, "c1", null, null, false);
        assertTrue(c1.acepta(carrito));
        assertFalse(c1.acepta(venta));
        assertFalse(c1.acepta(bodega));

        assertFalse(filtro("A", FiltroBitacora.Lugar.TODOS, null, null, null, false).acepta(venta));
        assertTrue(filtro(null, FiltroBitacora.Lugar.TODOS, null, "vend", null, false).acepta(venta));
        assertFalse(filtro(null, FiltroBitacora.Lugar.TODOS, null, "vend", null, false).acepta(bodega));
        assertTrue(filtro(null, FiltroBitacora.Lugar.TODOS, null, null, FiltroBitacora.Tipo.ENVIO, false).acepta(bodega));
        assertFalse(filtro(null, FiltroBitacora.Lugar.TODOS, null, null, FiltroBitacora.Tipo.ENVIO, false).acepta(venta));
    }

    @Test
    public void carritoSinIdEsTodos() {
        FiltroBitacora f = filtro(null, FiltroBitacora.Lugar.CARRITO, null, null, null, false);
        assertEquals(FiltroBitacora.Lugar.TODOS, f.lugar);
    }

    @Test
    public void fusionJuntaLosTresTipos() {
        assertEquals(FiltroBitacora.Tipo.FUSION, FiltroBitacora.Tipo.de("FUSION"));
        assertEquals(FiltroBitacora.Tipo.FUSION, FiltroBitacora.Tipo.de("FUSION_ENTRADA"));
        assertEquals(FiltroBitacora.Tipo.FUSION, FiltroBitacora.Tipo.de("FUSION_SALIDA"));
        assertEquals(FiltroBitacora.Tipo.AGREGAR, FiltroBitacora.Tipo.de("AGREGAR"));
        assertNull(FiltroBitacora.Tipo.de("OTRO"));
    }

    @Test
    public void bajasGrandesSonCincoUnidadesOMas() {
        FiltroBitacora f = filtro(null, FiltroBitacora.Lugar.TODOS, null, null, null, true);
        assertTrue(f.acepta(mov("c1", "A", "VENTA", 9, 4, "u", AHORA)));
        assertFalse(f.acepta(mov("c1", "A", "VENTA", 9, 5, "u", AHORA)));
        assertFalse(f.acepta(mov(null, "A", "AGREGAR", 0, 20, "u", AHORA)));
        assertTrue(FiltroBitacora.esBajaGrande(mov(null, "A", "ENVIO", 20, 10, "u", AHORA)));
    }

    @Test
    public void sinFechaNoPasa() {
        assertFalse(FiltroBitacora.porDefecto(AHORA).acepta(mov("c1", "A", "VENTA", 3, 2, "u", null)));
    }
}
