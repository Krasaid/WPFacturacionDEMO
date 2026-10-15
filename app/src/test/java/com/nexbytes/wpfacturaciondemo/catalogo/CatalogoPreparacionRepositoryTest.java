package com.nexbytes.wpfacturaciondemo.catalogo;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.*;
import java.nio.file.Files;
import java.util.Collections;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

/** Prueba filesystem y fallos con codec JVM aislado; el JSON real se prueba en Android. */
public class CatalogoPreparacionRepositoryTest {
    @Rule public TemporaryFolder temporal = new TemporaryFolder();
    private final CatalogoPreparacionRepository.Codec codec = new CatalogoPreparacionRepository.Codec() {
        @Override public byte[] escribir(CatalogoPreparacion p) throws IOException {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            try (ObjectOutputStream out = new ObjectOutputStream(bytes)) { out.writeObject(p); }
            return bytes.toByteArray();
        }
        @Override public CatalogoPreparacion leer(byte[] datos) throws IOException {
            try (ObjectInputStream in = new ObjectInputStream(new ByteArrayInputStream(datos))) {
                return (CatalogoPreparacion) in.readObject();
            } catch (ClassNotFoundException | RuntimeException e) { throw new IOException(e); }
        }
    };
    private void verificar(File foto) throws IOException {
        byte[] bytes = Files.readAllBytes(foto.toPath());
        if (bytes.length < 2 || bytes[0] != 42) throw new IOException("Imagen danada");
    }
    private CatalogoPreparacionRepository repo() {
        return new CatalogoPreparacionRepository(temporal.getRoot(), codec, this::verificar);
    }
    private CatalogoFotoPreparacion importar(CatalogoPreparacionRepository r, CatalogoPreparacion p, int variante) throws IOException {
        return r.importar(p, new ByteArrayInputStream(new byte[]{42, (byte) variante, 4}), () -> true);
    }
    @Test public void guardarBorradorSinFotosYReabrir() throws Exception {
        CatalogoPreparacionRepository r = repo();
        CatalogoPreparacion p = CatalogoPreparacionTest.nueva("admin", "01");
        p.getFormulario().editarTexto("nombre", "");
        r.guardar(p, () -> true);
        CatalogoPreparacion guardada = repo().cargar("admin", "01");
        assertEquals("", guardada.getFormulario().getTexto("nombre"));
        assertTrue(guardada.getModificado() > 0);
        assertEquals(CatalogoPreparacionValidador.Estado.BORRADOR,
                CatalogoPreparacionValidador.estado(guardada, Collections.emptySet()));
    }
    @Test public void fotosPrincipalYEdicionPersistenAlCrearOtroRepositorio() throws Exception {
        CatalogoPreparacionRepository r = repo();
        CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        p.getFormulario().editarTexto("nombre", "Nombre local"); p.getFormulario().editarTexto("marca", "Enertek");
        p.agregar(importar(r, p, 1)); p.agregar(importar(r, p, 2));
        p.elegirPrincipal(p.getFotos().get(1).getId());
        r.guardar(p, () -> true);
        CatalogoPreparacion restaurada = repo().cargar("admin", "01");
        assertEquals(p.getPrincipal(), restaurada.getPrincipal());
        assertEquals(p.getFotos(), restaurada.getFotos());
        assertEquals("Nombre local", restaurada.getFormulario().getTexto("nombre"));
        assertEquals("Cargadores", restaurada.getFormulario().getTexto("categoria"));
        assertEquals("Enertek", restaurada.getFormulario().getTexto("marca"));
        assertEquals(CatalogoPreparacionValidador.Estado.PREPARADO,
                CatalogoPreparacionValidador.estado(restaurada, r.verificarFotos(restaurada)));
    }
    @Test public void idsLiteralesYAdministradoresSeSeparan() throws Exception {
        CatalogoPreparacionRepository r = repo();
        for (String uid : new String[]{"adminA", "adminB"}) for (String id : new String[]{"01", "1", " ..😀%\\ "}) {
            CatalogoPreparacion p = CatalogoPreparacionTest.nueva(uid, id);
            p.getFormulario().editarTexto("marca", uid + id); r.guardar(p, () -> true);
        }
        for (String uid : new String[]{"adminA", "adminB"}) for (String id : new String[]{"01", "1", " ..😀%\\ "}) {
            assertEquals(uid + id, r.cargar(uid, id).getFormulario().getTexto("marca"));
        }
        assertNotEquals(r.directorio("adminA", "01"), r.directorio("adminA", "1"));
        assertNotEquals(r.directorio("adminA", "01"), r.directorio("adminB", "01"));
        assertNull(r.cargar("adminC", "01"));
    }
    @Test public void importacionDanadaNoCambiaMetadatosNiFotoAnterior() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        p.agregar(importar(r, p, 1)); r.guardar(p, () -> true);
        assertThrows(IOException.class, () -> r.importar(p, new ByteArrayInputStream(new byte[]{9, 9}), () -> true));
        assertEquals(p.getFotos(), r.cargar("admin", "01").getFotos());
        assertTrue(r.archivo(p, p.getFotos().get(0)).isFile());
    }
    @Test public void sustitucionFallidaDuranteLecturaConservaAnterior() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        p.agregar(importar(r, p, 1)); r.guardar(p, () -> true);
        InputStream cortado = new InputStream() {
            private boolean primero = true;
            @Override public int read() throws IOException { if (primero) { primero = false; return 42; } throw new IOException("Interrumpida"); }
        };
        assertThrows(IOException.class, () -> r.importar(p, cortado, () -> true));
        assertEquals(p.getPrincipal(), repo().cargar("admin", "01").getPrincipal());
    }
    @Test public void faltaDeEspacioNoConfirmaNiPierdePreparacionAnterior() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        r.guardar(p, () -> true);
        CatalogoPreparacionRepository lleno = new CatalogoPreparacionRepository(temporal.getRoot(), codec, this::verificar,
                CatalogoPreparacionRepository::escrituraAtomica, dir -> 0);
        p.getFormulario().editarTexto("nombre", "No confirmado");
        assertThrows(IOException.class, () -> lleno.guardar(p, () -> true));
        assertThrows(IOException.class, () -> importar(lleno, p, 1));
        assertEquals("Artículo", r.cargar("admin", "01").getFormulario().getTexto("nombre"));
    }
    @Test public void falloDeConfirmacionAtomicaConservaVersionAnterior() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        r.guardar(p, () -> true);
        CatalogoPreparacionRepository fallo = new CatalogoPreparacionRepository(temporal.getRoot(), codec, this::verificar,
                (destino, bytes) -> { if (destino.getName().equals("preparacion.json")) throw new IOException("Fallo de disco");
                    CatalogoPreparacionRepository.escrituraAtomica(destino, bytes); }, File::getUsableSpace);
        p.agregar(importar(r, p, 2));
        assertThrows(IOException.class, () -> fallo.guardar(p, () -> true));
        assertTrue(repo().cargar("admin", "01").getFotos().isEmpty());
    }
    @Test public void jsonDanadoRecuperaAnteriorYNoBorraFotosReferenciadas() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        CatalogoFotoPreparacion f = importar(r, p, 1); p.agregar(f); r.guardar(p, () -> true);
        p.eliminar(f.getId()); r.guardar(p, () -> true);
        assertTrue(r.archivo(p, f).exists());
        Files.write(new File(r.directorio("admin", "01"), "preparacion.json").toPath(), new byte[]{1});
        assertEquals(f.getId(), repo().cargar("admin", "01").getPrincipal());
    }
    @Test public void fotoDanadaDespuesDeImportacionImpideConfirmar() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        CatalogoFotoPreparacion f = importar(r, p, 1); p.agregar(f);
        Files.write(r.archivo(p, f).toPath(), new byte[]{42, 9});
        assertThrows(IOException.class, () -> r.guardar(p, () -> true));
        assertNull(r.cargar("admin", "01"));
    }
    @Test public void mismoContenidoNoDuplicaArchivos() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        CatalogoFotoPreparacion a = importar(r, p, 1), b = importar(r, p, 1);
        assertEquals(a, b);
        p.agregar(a); p.agregar(b);
        assertEquals(1, p.getFotos().size());
    }
    @Test public void autorizacionRevocadaImpideImportacionYGuardado() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        r.guardar(p, () -> true);
        assertThrows(IOException.class, () -> r.guardar(p, () -> false));
        assertThrows(IOException.class, () -> r.importar(p, new ByteArrayInputStream(new byte[]{42, 1}), () -> false));
        assertNotNull(r.cargar("admin", "01"));
    }
    @Test public void interrupcionDeSesionEnMitadDeCopiaNoGeneraReferencia() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        r.guardar(p, () -> true); AtomicBoolean autorizado = new AtomicBoolean(true);
        InputStream in = new ByteArrayInputStream(new byte[]{42, 1}) {
            @Override public synchronized int read(byte[] b, int off, int len) {
                int n = super.read(b, off, len); autorizado.set(false); return n;
            }
        };
        assertThrows(IOException.class, () -> r.importar(p, in, autorizado::get));
        assertTrue(r.cargar("admin", "01").getFotos().isEmpty());
    }
    @Test public void metadatosDeOtraIdentidadNoSeAceptan() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        r.guardar(p, () -> true);
        File dir = r.directorio("otro", "01"); assertTrue(dir.mkdirs());
        Files.copy(new File(r.directorio("admin", "01"), "preparacion.json").toPath(), new File(dir, "preparacion.json").toPath());
        assertThrows(IOException.class, () -> r.cargar("otro", "01"));
    }
    @Test public void temporalHuerfanoNoSeInterpretaComoFotoGuardada() throws Exception {
        CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = CatalogoPreparacionTest.valida();
        r.guardar(p, () -> true);
        File fotos = new File(r.directorio("admin", "01"), "fotos"); assertTrue(fotos.mkdirs());
        Files.write(new File(fotos, "interrumpida.importando").toPath(), new byte[]{42});
        assertTrue(repo().cargar("admin", "01").getFotos().isEmpty());
    }
}
