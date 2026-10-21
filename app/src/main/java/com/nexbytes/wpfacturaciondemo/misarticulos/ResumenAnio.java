package com.nexbytes.wpfacturaciondemo.misarticulos;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Año de un vendedor: solo totales por mes, sin lista de productos. Cada mes sale de consultas de
 * agregación (count y sum en el servidor), sin descargar documentos.
 */
public final class ResumenAnio {

    private ResumenAnio() {}

    public static final class Mes {
        private final String clave;
        private final long articulos;
        private final long tickets;
        private final double total;
        private final double ganancia;

        public Mes(String clave, long articulos, long tickets, double total, double ganancia) {
            this.clave = clave;
            this.articulos = articulos;
            this.tickets = tickets;
            this.total = ResumenArticulos.redondear(total);
            this.ganancia = ResumenArticulos.redondear(ganancia);
        }

        /** "yyyy-MM". */
        public String getClave() { return clave; }
        public long getArticulos() { return articulos; }
        public long getTickets() { return tickets; }
        public double getTotal() { return total; }
        public double getGanancia() { return ganancia; }
    }

    public static final class Totales {
        private final List<Mes> meses;
        private final long articulos;
        private final long tickets;
        private final double total;
        private final double ganancia;

        Totales(List<Mes> meses, long articulos, long tickets, double total, double ganancia) {
            this.meses = Collections.unmodifiableList(meses);
            this.articulos = articulos;
            this.tickets = tickets;
            this.total = total;
            this.ganancia = ganancia;
        }

        /** Meses en orden (enero primero). */
        public List<Mes> getMeses() { return meses; }
        public long getArticulos() { return articulos; }
        public long getTickets() { return tickets; }
        public double getTotal() { return total; }
        public double getGanancia() { return ganancia; }
    }

    /**
     * Un mes a partir de las agregaciones del servidor.
     *
     * @param tickets          count() de las ventas no anuladas del mes
     * @param total            sum(total_ticket) de esas ventas
     * @param ganancia         sum(ganancia_vendedor_total) de esas ventas
     * @param unidadesItems    sum(cantidad) de todos los items del mes (los items no saben si su venta se anuló)
     * @param unidadesAnuladas sum(cantidad) de los items de las ventas anuladas del mes
     */
    public static Mes mes(String clave, long tickets, double total, double ganancia,
                          long unidadesItems, long unidadesAnuladas) {
        return new Mes(clave, Math.max(0, unidadesItems - unidadesAnuladas), tickets, total, ganancia);
    }

    /** Totales del año; los meses se ordenan por clave. */
    public static Totales totales(List<Mes> meses) {
        List<Mes> ordenados = new ArrayList<>(meses);
        ordenados.sort((a, b) -> a.clave.compareTo(b.clave));
        long articulos = 0, tickets = 0;
        double total = 0, ganancia = 0;
        for (Mes m : ordenados) {
            articulos += m.articulos;
            tickets += m.tickets;
            total += m.total;
            ganancia += m.ganancia;
        }
        return new Totales(ordenados, articulos, tickets,
                ResumenArticulos.redondear(total), ResumenArticulos.redondear(ganancia));
    }
}
