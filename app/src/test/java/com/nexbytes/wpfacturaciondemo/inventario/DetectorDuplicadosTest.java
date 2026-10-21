package com.nexbytes.wpfacturaciondemo.inventario;

import com.nexbytes.wpfacturaciondemo.inventario.DetectorDuplicados.Grupo;

import org.junit.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

public class DetectorDuplicadosTest {

    // --- comparable ---

    @Test public void audifonoSingularYPluralSinTildeDanLoMismo() {
        assertEquals(DetectorDuplicados.comparable("Audífono Siaowe"),
                DetectorDuplicados.comparable("audifonos siaowe"));
    }

    @Test public void signosEspaciosYMayusculasNoImportan() {
        assertEquals(DetectorDuplicados.comparable("Cable USB-C  (1m)"),
                DetectorDuplicados.comparable("cable usb c 1m"));
        assertEquals(DetectorDuplicados.comparable("  CARGADOR   rápido. "),
                DetectorDuplicados.comparable("cargador rapido"));
    }

    @Test public void pluralConEsYConSDanLaMismaRaiz() {
        assertEquals(DetectorDuplicados.comparable("Cargadores"), DetectorDuplicados.comparable("Cargador"));
        assertEquals(DetectorDuplicados.comparable("Cables"), DetectorDuplicados.comparable("Cable"));
        assertEquals(DetectorDuplicados.comparable("Focos LEDs"), DetectorDuplicados.comparable("Foco LED"));
    }

    @Test public void numerosNoSeTocan() {
        assertNotEquals(DetectorDuplicados.comparable("Foco 15 Watts"), DetectorDuplicados.comparable("Foco 18 Watts"));
        assertEquals("foco 15w", DetectorDuplicados.comparable("Foco 15W"));
    }

    @Test public void nombreVacioONuloDaVacio() {
        assertEquals("", DetectorDuplicados.comparable(null));
        assertEquals("", DetectorDuplicados.comparable("  -- "));
    }

    // --- posibleMismo ---

    @Test public void unaLetraDeDiferenciaEsPosible() {
        assertTrue(posible("Audifono Siaowe", "Audifono Siaowi"));
        assertTrue(posible("Audifono Siaowe", "Audifono Siaoe"));
        assertTrue(posible("Parlante Bluetooth", "Parlante Bluetoth"));
    }

    @Test public void numerosDistintosNuncaSonPosibles() {
        assertFalse(posible("Foco 15 Watts", "Foco 18 Watts"));
        assertFalse(posible("Memoria 32GB", "Memoria 64GB"));
    }

    @Test public void dosPalabrasDistintasOPalabraCortaNoSonPosibles() {
        assertFalse(posible("Audifono Siaowe Negro", "Audifona Siaowi Negro"));
        assertFalse(posible("Cable tipo A", "Cable tipo C"));
        assertFalse(posible("Cargador Samsung", "Cargador Samsung Original"));
    }

    // --- agrupar ---

    @Test public void casoRealAudifonosAgrupaYFocosNo() {
        List<Grupo<P>> grupos = agrupar(
                p("01", "Audífono Siaowe"),
                p("1", "audifonos siaowe"),
                p("F15", "Foco 15 Watts"),
                p("F18", "Foco 18 Watts"));

        assertEquals(1, grupos.size());
        assertEquals(Arrays.asList("01", "1"), ids(grupos.get(0)));
        assertFalse(grupos.get(0).isPosible());
    }

    @Test public void grupoConUnaLetraDeDiferenciaSeMarcaPosible() {
        List<Grupo<P>> grupos = agrupar(p("a", "Audifono Siaowe"), p("b", "Audifono Siaowi"));

        assertEquals(1, grupos.size());
        assertTrue(grupos.get(0).isPosible());
    }

    @Test public void tresIgualesFormanUnSoloGrupo() {
        List<Grupo<P>> grupos = agrupar(p("a", "Mouse"), p("b", "mouse"), p("c", "MOUSES"), p("d", "Teclado"));

        assertEquals(1, grupos.size());
        assertEquals(Arrays.asList("a", "b", "c"), ids(grupos.get(0)));
    }

    @Test public void parMarcadoComoNoSonElMismoSeOculta() {
        P a = p("a", "Mouse");
        P b = p("b", "mouse", "a");

        assertTrue(agrupar(a, b).isEmpty());
    }

    @Test public void laMarcaFuncionaDesdeCualquieraDeLosDos() {
        P a = p("a", "Mouse", "b");
        P b = p("b", "mouse");

        assertTrue(agrupar(a, b).isEmpty());
    }

    @Test public void marcarUnParNoOcultaAUnTerceroQueSiCoincide() {
        P a = p("a", "Mouse", "b");
        P b = p("b", "mouse");
        P c = p("c", "Mouses");

        List<Grupo<P>> grupos = agrupar(a, b, c);

        assertEquals(1, grupos.size());
        assertEquals(Arrays.asList("a", "b", "c"), ids(grupos.get(0)));
    }

    @Test public void productosSinNombreNoSeAgrupan() {
        assertTrue(agrupar(p("a", ""), p("b", null)).isEmpty());
    }

    // --- parecidos (al crear un producto) ---

    @Test public void alCrearEncuentraElMismoNombreConPluralYTildes() {
        List<P> encontrados = DetectorDuplicados.parecidos("audifonos siaowe",
                Arrays.asList(p("01", "Audífono Siaowe"), p("F15", "Foco 15 Watts")), x -> x.nombre);

        assertEquals(1, encontrados.size());
        assertEquals("01", encontrados.get(0).id);
    }

    @Test public void alCrearIncluyeLosDeUnaLetraDeDiferencia() {
        List<P> encontrados = DetectorDuplicados.parecidos("Audifono Siaowi",
                Arrays.asList(p("01", "Audífono Siaowe"), p("02", "Audifono Siaowe Negro")), x -> x.nombre);

        assertEquals(1, encontrados.size());
        assertEquals("01", encontrados.get(0).id);
    }

    @Test public void alCrearOtroNumeroNoEsParecido() {
        assertTrue(DetectorDuplicados.parecidos("Foco 18 Watts",
                Arrays.asList(p("F15", "Foco 15 Watts")), x -> x.nombre).isEmpty());
    }

    @Test public void alCrearConNombreVacioNoHayParecidos() {
        assertTrue(DetectorDuplicados.parecidos("  ", Arrays.asList(p("a", "Mouse")), x -> x.nombre).isEmpty());
    }

    // --- agruparDescartados ---

    @Test public void descartadosUneLosProductosMarcadosEntreSi() {
        List<Grupo<P>> grupos = descartados(
                p("a", "Mouse", "b"), p("b", "mouse", "a"), p("c", "Teclado"));

        assertEquals(1, grupos.size());
        assertEquals(Arrays.asList("a", "b"), ids(grupos.get(0)));
    }

    @Test public void descartadosFuncionaConLaMarcaEnUnSoloSentido() {
        List<Grupo<P>> grupos = descartados(p("a", "Mouse"), p("b", "mouse", "a"));

        assertEquals(1, grupos.size());
    }

    @Test public void descartadosDeTresQuedanEnUnSoloGrupo() {
        List<Grupo<P>> grupos = descartados(
                p("a", "Mouse", "b", "c"), p("b", "mouse", "a", "c"), p("c", "Mouses", "a", "b"));

        assertEquals(1, grupos.size());
        assertEquals(Arrays.asList("a", "b", "c"), ids(grupos.get(0)));
    }

    @Test public void descartadosIgnoraMarcasHaciaProductosQueNoEstan() {
        assertTrue(descartados(p("a", "Mouse", "inactivo")).isEmpty());
    }

    // --- indiceQueSeQueda ---

    @Test public void seQuedaElDeMasVentas() {
        assertEquals(1, DetectorDuplicados.indiceQueSeQueda(new long[] {3, 10}, new long[] {50, 0}));
    }

    @Test public void siEmpatanEnVentasSeQuedaElDeMasStock() {
        assertEquals(1, DetectorDuplicados.indiceQueSeQueda(new long[] {4, 4, 1}, new long[] {2, 9, 99}));
    }

    @Test public void siEmpatanEnTodoSeQuedaElPrimero() {
        assertEquals(0, DetectorDuplicados.indiceQueSeQueda(new long[] {0, 0}, new long[] {0, 0}));
    }

    // --- ayudas ---

    private static final class P {
        final String id;
        final String nombre;
        final List<String> noDuplicadoDe;

        P(String id, String nombre, List<String> noDuplicadoDe) {
            this.id = id;
            this.nombre = nombre;
            this.noDuplicadoDe = noDuplicadoDe;
        }
    }

    private static P p(String id, String nombre, String... noDuplicadoDe) {
        return new P(id, nombre, Arrays.asList(noDuplicadoDe));
    }

    private static List<Grupo<P>> agrupar(P... productos) {
        return DetectorDuplicados.agrupar(Arrays.asList(productos), x -> x.id, x -> x.nombre, x -> x.noDuplicadoDe);
    }

    private static List<Grupo<P>> descartados(P... productos) {
        return DetectorDuplicados.agruparDescartados(Arrays.asList(productos), x -> x.id, x -> x.noDuplicadoDe);
    }

    private static List<String> ids(Grupo<P> grupo) {
        List<String> r = new ArrayList<>();
        for (P x : grupo.getProductos()) r.add(x.id);
        return r;
    }

    private static boolean posible(String a, String b) {
        return DetectorDuplicados.posibleMismo(DetectorDuplicados.comparable(a), DetectorDuplicados.comparable(b));
    }
}
