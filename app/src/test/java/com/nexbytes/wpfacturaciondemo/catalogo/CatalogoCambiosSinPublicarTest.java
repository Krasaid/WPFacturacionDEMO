package com.nexbytes.wpfacturaciondemo.catalogo;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Compara la preparacion local (fotos por hash) con lo publicado (fotos por URL). */
public class CatalogoCambiosSinPublicarTest {
    private static final String ID = "01";
    private static final String U_A = "https://w.example/f/a.webp", U_B = "https://w.example/f/b.webp",
            U_C = "https://w.example/f/c.webp";

    private static ProductoPublico publicado(List<String> imagenes) {
        return new ProductoPublico(ID, "Cable", "cable", "Cables", "Marca", Arrays.asList("USB-C"),
                imagenes.get(0), imagenes, "disponible", true, true, 2.5, null);
    }

    private static FilaCatalogo fila(ProductoPublico publico) {
        return new FilaCatalogo(new ProductoMaestroCatalogo(ID, "Cable", true), publico, true);
    }

    /** Preparacion identica a lo publicado: fotos a, b, c con principal a. */
    private static CatalogoPreparacion igualALoPublicado(ProductoPublico publico) {
        CatalogoPreparacion p = new CatalogoPreparacion("admin", CatalogoFormularioBorrador.desde(fila(publico)));
        p.agregar(CatalogoPreparacionTest.foto('a'));
        p.agregar(CatalogoPreparacionTest.foto('b'));
        p.agregar(CatalogoPreparacionTest.foto('c'));
        Map<String, String> mapa = new LinkedHashMap<>();
        mapa.put(CatalogoPreparacionTest.foto('a').getId(), U_A);
        mapa.put(CatalogoPreparacionTest.foto('b').getId(), U_B);
        mapa.put(CatalogoPreparacionTest.foto('c').getId(), U_C);
        p.registrarPublicacion(mapa);
        return p;
    }

    private static boolean hayCambios(CatalogoPreparacion p, ProductoPublico publico) {
        return new CatalogoFilaPreparacion(fila(publico), p, null).hasCambiosLocales();
    }

    @Test public void igualALoPublicadoNoTieneCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_B, U_C));
        assertFalse(hayCambios(igualALoPublicado(publico), publico));
    }

    @Test public void textoCambiadoTieneCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_B, U_C));
        CatalogoPreparacion p = igualALoPublicado(publico);
        p.getFormulario().editarTexto("nombre", "Cable nuevo");
        assertTrue(hayCambios(p, publico));
    }

    @Test public void conectoresDisponibilidadDestacadoYOrdenCuentan() {
        ProductoPublico publico = publicado(Arrays.asList(U_A));
        CatalogoPreparacion conector = igualALoPublicadoCon1(publico);
        conector.getFormulario().agregarConector("Lightning");
        assertTrue(hayCambios(conector, publico));
        CatalogoPreparacion disponibilidad = igualALoPublicadoCon1(publico);
        disponibilidad.getFormulario().editarTexto("disponibilidad", "agotado");
        assertTrue(hayCambios(disponibilidad, publico));
        CatalogoPreparacion destacado = igualALoPublicadoCon1(publico);
        destacado.getFormulario().editarDestacado(false);
        assertTrue(hayCambios(destacado, publico));
        CatalogoPreparacion orden = igualALoPublicadoCon1(publico);
        orden.getFormulario().editarTexto("orden", "3");
        assertTrue(hayCambios(orden, publico));
        assertFalse(hayCambios(igualALoPublicadoCon1(publico), publico));
    }

    private static CatalogoPreparacion igualALoPublicadoCon1(ProductoPublico publico) {
        CatalogoPreparacion p = new CatalogoPreparacion("admin", CatalogoFormularioBorrador.desde(fila(publico)));
        p.agregar(CatalogoPreparacionTest.foto('a'));
        p.registrarPublicacion(Collections.singletonMap(CatalogoPreparacionTest.foto('a').getId(), U_A));
        return p;
    }

    @Test public void fotoQuitadaTieneCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_B, U_C));
        CatalogoPreparacion p = igualALoPublicado(publico);
        p.eliminar(CatalogoPreparacionTest.foto('c').getId());
        assertTrue(hayCambios(p, publico));
    }

    @Test public void fotoReordenadaTieneCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_B, U_C));
        // Mismas fotos y misma principal, pero b y c intercambian posicion en la pantalla.
        CatalogoPreparacion p = new CatalogoPreparacion("admin", CatalogoFormularioBorrador.desde(fila(publico)));
        p.agregar(CatalogoPreparacionTest.foto('a'));
        p.agregar(CatalogoPreparacionTest.foto('c'));
        p.agregar(CatalogoPreparacionTest.foto('b'));
        p.registrarPublicacion(igualALoPublicado(publico).getFotosPublicadas());
        assertTrue(hayCambios(p, publico));
    }

    @Test public void principalCambiadaTieneCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_B, U_C));
        CatalogoPreparacion p = igualALoPublicado(publico);
        p.elegirPrincipal(CatalogoPreparacionTest.foto('b').getId());
        assertEquals(Arrays.asList(CatalogoPreparacionTest.foto('b'), CatalogoPreparacionTest.foto('a'),
                CatalogoPreparacionTest.foto('c')), p.getFotosEnOrdenDePublicacion());
        assertTrue(hayCambios(p, publico));
    }

    @Test public void fotoNuevaSinUrlPublicadaTieneCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A));
        CatalogoPreparacion p = igualALoPublicadoCon1(publico);
        p.agregar(CatalogoPreparacionTest.foto('d'));
        assertTrue(hayCambios(p, publico));
    }

    @Test public void archivoViejoSinMapaTieneCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_B, U_C));
        CatalogoPreparacion p = igualALoPublicado(publico);
        p.registrarPublicacion(Collections.emptyMap()); // lo que produce la lectura tolerante de un JSON sin "publicadas"
        assertTrue(p.getOrdenPublicado().isEmpty());
        assertTrue(hayCambios(p, publico));
    }

    @Test public void lasUrlsPublicadasDebenCoincidirConLoQueHayEnLaWeb() {
        // El documento remoto fue publicado de nuevo desde otro dispositivo con otra galeria.
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_C, U_B));
        assertTrue(hayCambios(igualALoPublicado(publico), publico));
    }

    @Test public void sinPreparacionLocalNoHayCambios() {
        ProductoPublico publico = publicado(Arrays.asList(U_A));
        assertFalse(new CatalogoFilaPreparacion(fila(publico), null, null).hasCambiosLocales());
    }

    @Test public void copiarConservaLoPublicadoYElOrden() {
        ProductoPublico publico = publicado(Arrays.asList(U_A, U_B, U_C));
        CatalogoPreparacion copia = igualALoPublicado(publico).copiar();
        assertEquals(Arrays.asList(CatalogoPreparacionTest.foto('a').getId(), CatalogoPreparacionTest.foto('b').getId(),
                CatalogoPreparacionTest.foto('c').getId()), copia.getOrdenPublicado());
        assertFalse(hayCambios(copia, publico));
    }
}
