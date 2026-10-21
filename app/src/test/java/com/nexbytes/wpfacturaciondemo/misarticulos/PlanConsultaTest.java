package com.nexbytes.wpfacturaciondemo.misarticulos;

import com.nexbytes.wpfacturaciondemo.misarticulos.PlanConsulta.Rango;

import org.junit.Test;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class PlanConsultaTest {

    private static final LocalDate HOY = LocalDate.of(2026, 10, 10);

    // --- días ---

    @Test public void elMesEnCursoLlegaHastaHoySinDiasFuturos() {
        List<LocalDate> dias = PlanConsulta.dias(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1), HOY);

        assertEquals(10, dias.size());
        assertEquals(HOY, dias.get(dias.size() - 1));
    }

    @Test public void unPeriodoFuturoNoTieneDias() {
        assertTrue(PlanConsulta.dias(LocalDate.of(2026, 11, 1), LocalDate.of(2026, 12, 1), HOY).isEmpty());
    }

    @Test public void hoyNoEstaCerradoYAyerSi() {
        assertFalse(PlanConsulta.diaCerrado(HOY, HOY));
        assertTrue(PlanConsulta.diaCerrado(HOY.minusDays(1), HOY));
    }

    @Test public void sinCacheSeConsultaTodoEnUnSoloRango() {
        List<Rango> rangos = rangos(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1), set());

        assertEquals(1, rangos.size());
        assertEquals(LocalDate.of(2026, 10, 1), rangos.get(0).getDesde());
        assertEquals(LocalDate.of(2026, 10, 11), rangos.get(0).getHasta());
    }

    @Test public void conTodoGuardadoSoloSeConsultaHoy() {
        List<Rango> rangos = rangos(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1),
                set("2026-10-01", "2026-10-02", "2026-10-03", "2026-10-04", "2026-10-05",
                        "2026-10-06", "2026-10-07", "2026-10-08", "2026-10-09"));

        assertEquals(1, rangos.size());
        assertEquals(HOY, rangos.get(0).getDesde());
        assertEquals(HOY.plusDays(1), rangos.get(0).getHasta());
    }

    @Test public void hoySeConsultaAunqueEsteEnLaCache() {
        List<Rango> rangos = rangos(HOY, HOY.plusDays(1), set(HOY.toString()));

        assertEquals(1, rangos.size());
        assertEquals(HOY, rangos.get(0).getDesde());
    }

    @Test public void huecosEnLaCacheDanVariosRangos() {
        List<Rango> rangos = rangos(LocalDate.of(2026, 10, 1), LocalDate.of(2026, 11, 1),
                set("2026-10-01", "2026-10-02", "2026-10-03", "2026-10-06"));

        assertEquals(2, rangos.size());
        assertEquals(Arrays.asList("2026-10-04", "2026-10-05"), rangos.get(0).getFechas());
        assertEquals(LocalDate.of(2026, 10, 7), rangos.get(1).getDesde());
        assertEquals(LocalDate.of(2026, 10, 11), rangos.get(1).getHasta());
    }

    @Test public void unMesPasadoCompletoEnLaCacheNoConsultaNada() {
        LocalDate desde = LocalDate.of(2026, 9, 1);
        Set<String> guardados = new HashSet<>();
        for (LocalDate d = desde; d.isBefore(LocalDate.of(2026, 10, 1)); d = d.plusDays(1)) guardados.add(d.toString());

        assertTrue(rangos(desde, LocalDate.of(2026, 10, 1), guardados).isEmpty());
    }

    @Test public void unDiaPasadoElegidoSinCacheSeConsultaSolo() {
        LocalDate dia = LocalDate.of(2026, 10, 3);
        List<Rango> rangos = rangos(dia, dia.plusDays(1), set());

        assertEquals(1, rangos.size());
        assertEquals(Arrays.asList("2026-10-03"), rangos.get(0).getFechas());
    }

    // --- meses ---

    @Test public void elAnioEnCursoLlegaHastaElMesActual() {
        List<YearMonth> meses = PlanConsulta.meses(2026, YearMonth.of(2026, 10));

        assertEquals(10, meses.size());
        assertEquals(YearMonth.of(2026, 10), meses.get(9));
    }

    @Test public void unAnioPasadoTieneDoceMesesYUnoFuturoNinguno() {
        assertEquals(12, PlanConsulta.meses(2025, YearMonth.of(2026, 10)).size());
        assertTrue(PlanConsulta.meses(2027, YearMonth.of(2026, 10)).isEmpty());
    }

    @Test public void elMesEnCursoSiempreSeConsultaYLosCerradosGuardadosNo() {
        YearMonth actual = YearMonth.of(2026, 10);
        List<YearMonth> faltan = PlanConsulta.mesesAConsultar(PlanConsulta.meses(2026, actual), actual,
                set("2026-01", "2026-02", "2026-03", "2026-04", "2026-05", "2026-06", "2026-07", "2026-09", "2026-10"));

        assertEquals(Arrays.asList(YearMonth.of(2026, 8), YearMonth.of(2026, 10)), faltan);
    }

    // --- ayudas ---

    private static List<Rango> rangos(LocalDate desde, LocalDate hasta, Set<String> guardados) {
        return PlanConsulta.rangosAConsultar(PlanConsulta.dias(desde, hasta, HOY), HOY, guardados);
    }

    private static Set<String> set(String... claves) {
        return new HashSet<>(Arrays.asList(claves));
    }
}
