package com.nexbytes.wpfacturaciondemo.catalogo;

import org.junit.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import static org.junit.Assert.*;

public class CatalogoPreparacionTest {
    static CatalogoPreparacion nueva(String uid, String id) {
        return new CatalogoPreparacion(uid, CatalogoFormularioBorrador.desde(new FilaCatalogo(
                new ProductoMaestroCatalogo(id, "Artículo", true), null, true)));
    }
    static CatalogoFotoPreparacion foto(char c) {
        return new CatalogoFotoPreparacion(String.join("", Collections.nCopies(64, String.valueOf(c))));
    }
    static CatalogoPreparacion valida() {
        CatalogoPreparacion p = nueva("admin", "01");
        p.getFormulario().editarTexto("categoria", "Cargadores");
        return p;
    }
    @Test public void seleccionarUnaAsignaPrincipal() {
        CatalogoPreparacion p = CatalogoSeleccionFotos.aplicar(valida(), Collections.singletonList(foto('a')));
        assertEquals(1, p.getFotos().size());
        assertEquals(foto('a').getId(), p.getPrincipal());
    }
    @Test public void seleccionarTresConservaOrdenYUnaPrincipal() {
        CatalogoPreparacion p = CatalogoSeleccionFotos.aplicar(valida(), Arrays.asList(foto('a'), foto('b'), foto('c')));
        assertEquals(3, p.getFotos().size());
        assertEquals(foto('a').getId(), p.getPrincipal());
    }
    @Test public void cuartaSeRechazaSinModificarPreparacionAnterior() {
        CatalogoPreparacion p = CatalogoSeleccionFotos.aplicar(valida(), Arrays.asList(foto('a'), foto('b'), foto('c')));
        assertThrows(IllegalArgumentException.class, () -> CatalogoSeleccionFotos.aplicar(p, Collections.singletonList(foto('d'))));
        assertEquals(3, p.getFotos().size());
        assertEquals(foto('a').getId(), p.getPrincipal());
    }
    @Test public void resultadoExcesivoNoAgregaParcialmente() {
        CatalogoPreparacion p = valida(); p.agregar(foto('a'));
        assertThrows(IllegalArgumentException.class, () -> CatalogoSeleccionFotos.aplicar(p, Arrays.asList(foto('b'), foto('c'), foto('d'))));
        assertEquals(1, p.getFotos().size());
    }
    @Test public void repetidasPorContenidoNoSeDuplican() {
        CatalogoPreparacion p = CatalogoSeleccionFotos.aplicar(valida(), Arrays.asList(foto('a'), foto('a')));
        p = CatalogoSeleccionFotos.aplicar(p, Collections.singletonList(foto('a')));
        assertEquals(1, p.getFotos().size());
    }
    @Test public void cambiarYEliminarPrincipalTieneSucesoraDeterminista() {
        CatalogoPreparacion p = CatalogoSeleccionFotos.aplicar(valida(), Arrays.asList(foto('a'), foto('b'), foto('c')));
        p.elegirPrincipal(foto('b').getId());
        assertEquals(foto('b').getId(), p.getPrincipal());
        p.eliminar(foto('b').getId());
        assertEquals(foto('a').getId(), p.getPrincipal());
        p.eliminar(foto('a').getId()); p.eliminar(foto('c').getId());
        assertNull(p.getPrincipal());
    }
    @Test public void principalDebeExistir() {
        assertThrows(IllegalArgumentException.class, () -> valida().elegirPrincipal(foto('a').getId()));
    }
    @Test public void sustitucionExigeUnaFotoYMantieneLaAnteriorAnteError() {
        CatalogoPreparacion p = valida(); p.agregar(foto('a'));
        p.iniciarSeleccion("operacion", foto('a').getId());
        assertThrows(IllegalArgumentException.class, () -> CatalogoSeleccionFotos.aplicar(p, Arrays.asList(foto('b'), foto('c'))));
        assertEquals(foto('a').getId(), p.getPrincipal());
        CatalogoPreparacion resultado = CatalogoSeleccionFotos.aplicar(p, Collections.singletonList(foto('b')));
        assertEquals(foto('b').getId(), resultado.getPrincipal());
        assertNull(resultado.getSeleccionToken());
        assertEquals(foto('a').getId(), p.getPrincipal());
    }
    @Test public void sustituirPorOtraExistenteNoDuplicaNiElimina() {
        CatalogoPreparacion p = valida(); p.agregar(foto('a')); p.agregar(foto('b'));
        assertThrows(IllegalArgumentException.class, () -> p.sustituir(foto('a').getId(), foto('b')));
        assertEquals(2, p.getFotos().size());
    }
    @Test public void sinFotosSiempreEsBorradorAunqueExistaImagenPublica() {
        CatalogoPreparacion p = valida();
        p.getFormulario().editarTexto("imagen", "https://ejemplo.test/imagen.png");
        assertEquals(CatalogoPreparacionValidador.Estado.BORRADOR, CatalogoPreparacionValidador.estado(p, Collections.emptySet()));
    }
    @Test public void preparadoExigeContenidoYFotoPrivadaVerificada() {
        CatalogoPreparacion p = valida(); p.agregar(foto('a'));
        assertEquals(CatalogoPreparacionValidador.Estado.BORRADOR, CatalogoPreparacionValidador.estado(p, Collections.emptySet()));
        assertEquals(CatalogoPreparacionValidador.Estado.PREPARADO,
                CatalogoPreparacionValidador.estado(p, Collections.singleton(foto('a').getId())));
        for (String campo : new String[]{"nombre", "categoria", "disponibilidad"}) {
            CatalogoPreparacion copia = p.copiar();
            copia.getFormulario().editarTexto(campo, "\u00a0\u2003");
            assertEquals(CatalogoPreparacionValidador.Estado.BORRADOR,
                    CatalogoPreparacionValidador.estado(copia, Collections.singleton(foto('a').getId())));
        }
    }
    @Test public void categoriaAnteriorFueraDeSugerenciasSigueValida() {
        CatalogoPreparacion p = valida(); p.agregar(foto('a'));
        p.getFormulario().editarTexto("categoria", "Categoría histórica");
        assertEquals(CatalogoPreparacionValidador.Estado.PREPARADO,
                CatalogoPreparacionValidador.estado(p, Collections.singleton(foto('a').getId())));
    }
    @Test public void validacionLocalNoDependeDeOrdenBusquedaOUrl() {
        CatalogoPreparacion p = valida(); p.agregar(foto('a'));
        p.getFormulario().editarTexto("orden", "texto pendiente");
        p.getFormulario().editarTexto("imagen", "referencia antigua");
        assertEquals(CatalogoPreparacionValidador.Estado.PREPARADO,
                CatalogoPreparacionValidador.estado(p, Collections.singleton(foto('a').getId())));
    }
    @Test public void copiaNoComparteEdicionNiFotosYConservaIdentidad() {
        CatalogoPreparacion p = valida(); p.agregar(foto('a'));
        CatalogoPreparacion copia = p.copiar();
        copia.getFormulario().editarTexto("nombre", "Otro"); copia.eliminar(foto('a').getId());
        assertEquals("Artículo", p.getFormulario().getTexto("nombre"));
        assertEquals(1, p.getFotos().size());
        assertEquals("01", copia.getId());
    }
    @Test public void fotografiaNoAceptaRutasNiUrls() {
        for (String valor : new String[]{"../archivo", "content://imagen", "file:///a", "https://ejemplo.test/a", "01"}) {
            assertThrows(IllegalArgumentException.class, () -> new CatalogoFotoPreparacion(valor));
        }
    }
    @Test public void edicionLocalConservaCamposTecnicosYEstadoPublicado() throws Exception {
        ProductoPublico publico = CatalogoDocumentoMapper.mapearPublico(CatalogoPruebasDatos.publico("01", true));
        CatalogoPreparacion p = new CatalogoPreparacion("admin", CatalogoFormularioBorrador.desde(new FilaCatalogo(
                new ProductoMaestroCatalogo("01", "Maestro", true), publico, true)));
        p.getFormulario().editarTexto("nombre", "Nombre local");
        p.getFormulario().editarTexto("categoria", "Otra");
        p.getFormulario().editarTexto("marca", "Marca editada");
        p.agregar(foto('a'));
        CatalogoFormularioBorrador f = p.copiar().getFormulario();
        assertEquals(publico.getBusqueda(), f.getTexto("busqueda"));
        assertEquals(Double.toString(publico.getOrden()), f.getTexto("orden"));
        assertEquals(publico.getImagen(), f.getTexto("imagen"));
        assertEquals(publico.getConectores(), f.getConectores());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, f.getEstadoEditorial());
        assertTrue(f.isActivo());
        assertEquals(publico.getActualizado(), f.getActualizado());
        assertEquals(publico.getNombre(), f.original().getNombre());
        assertEquals("Nombre local", f.getTexto("nombre"));
        assertEquals("Marca editada", f.getTexto("marca"));
    }
}
