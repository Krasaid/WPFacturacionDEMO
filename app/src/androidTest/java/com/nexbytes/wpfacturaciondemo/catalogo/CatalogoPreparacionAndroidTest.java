package com.nexbytes.wpfacturaciondemo.catalogo;

import android.app.Activity;
import android.content.ClipData;
import android.content.Context;
import android.content.res.Configuration;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.media.ExifInterface;
import android.net.Uri;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.widget.ImageView;
import com.nexbytes.wpfacturaciondemo.admin.CatalogoGaleriaLayout;
import com.nexbytes.wpfacturaciondemo.admin.EditarProductoPublicoActivity;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import com.google.firebase.Timestamp;
import com.nexbytes.wpfacturaciondemo.R;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import java.io.*;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import static org.junit.Assert.*;

/** No abre pantallas conectadas, no usa Firebase ni escribe fuera del almacenamiento de pruebas. */
@RunWith(AndroidJUnit4.class)
public class CatalogoPreparacionAndroidTest {
    private File raiz;
    private final CatalogoImagenProcesador procesador = new CatalogoImagenProcesador();
    @Before public void crear() throws Exception {
        // El paquete de pruebas puede no tener almacenamiento propio; se usa el cache de la app bajo prueba.
        File cache = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        raiz = Files.createTempDirectory(cache.toPath(), "catalogo-aislado-").toFile();
    }
    @After public void limpiar() throws Exception {
        if (raiz == null) return;
        File cache = InstrumentationRegistry.getInstrumentation().getTargetContext().getCacheDir();
        assertEquals(cache.getCanonicalFile(), raiz.getCanonicalFile().getParentFile());
        try (java.util.stream.Stream<java.nio.file.Path> rutas = Files.walk(raiz.toPath())) {
            for (java.nio.file.Path ruta : (Iterable<java.nio.file.Path>) rutas.sorted(java.util.Comparator.reverseOrder())::iterator)
                Files.deleteIfExists(ruta);
        }
    }
    private <T> T io(Callable<T> tarea) throws Exception {
        return CatalogoTrabajoLocal.IO.submit(tarea).get(30, TimeUnit.SECONDS);
    }
    private CatalogoPreparacion nueva() {
        CatalogoFormularioBorrador f = CatalogoFormularioBorrador.desde(new FilaCatalogo(
                new ProductoMaestroCatalogo("01", "Producto", true), null, true));
        f.editarTexto("categoria", "Cargadores");
        return new CatalogoPreparacion("admin-aislado", f);
    }
    private CatalogoPreparacionRepository repo() {
        return new CatalogoPreparacionRepository(new File(raiz, "preparaciones"), new CatalogoPreparacionJson(), procesador);
    }
    private byte[] imagen(Bitmap.CompressFormat formato, int color) {
        Bitmap b = Bitmap.createBitmap(400, 200, Bitmap.Config.ARGB_8888);
        b.eraseColor(color);
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        assertTrue(b.compress(formato, 90, out)); b.recycle();
        return out.toByteArray();
    }
    @Test public void jpgYPngRealesSeImportanYSeRecuperanSinUriOriginal() throws Exception {
        byte[] jpg = imagen(Bitmap.CompressFormat.JPEG, Color.RED), png = imagen(Bitmap.CompressFormat.PNG, Color.BLUE);
        io(() -> {
            CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = nueva();
            try (InputStream in = new ByteArrayInputStream(jpg)) { p.agregar(r.importar(p, in, () -> true)); }
            try (InputStream in = new ByteArrayInputStream(png)) { p.agregar(r.importar(p, in, () -> true)); }
            p.elegirPrincipal(p.getFotos().get(1).getId()); r.guardar(p, () -> true);
            CatalogoPreparacion recuperada = repo().cargar(p.getUid(), p.getId());
            assertEquals(p.getFotos(), recuperada.getFotos());
            assertEquals(p.getPrincipal(), recuperada.getPrincipal());
            assertEquals(CatalogoPreparacionValidador.Estado.PREPARADO,
                    CatalogoPreparacionValidador.estado(recuperada, r.verificarFotos(recuperada)));
            return null;
        });
    }
    @Test public void jsonRealConservaOnceCamposOriginalesYEdicionLocal() throws Exception {
        ProductoPublico original = new ProductoPublico("01", "Nombre público", "busqueda original", "Categoría anterior",
                "Marca anterior", Arrays.asList("USB-C", "USB-A"), "https://ejemplo.test/foto.png", "agotado", true, true,
                2.75, new Timestamp(100, 123));
        CatalogoPreparacion p = new CatalogoPreparacion("admin", CatalogoFormularioBorrador.desde(new FilaCatalogo(
                new ProductoMaestroCatalogo("01", "Maestro", true), original, true)));
        p.getFormulario().editarTexto("nombre", "Editado"); p.getFormulario().editarTexto("categoria", "Cables");
        p.getFormulario().editarTexto("marca", "Enertek");
        p.iniciarSeleccion("operacion-pendiente", null);
        CatalogoPreparacionJson codec = new CatalogoPreparacionJson();
        CatalogoPreparacion copia = codec.leer(codec.escribir(p));
        assertEquals("Editado", copia.getFormulario().getTexto("nombre"));
        assertEquals("Cables", copia.getFormulario().getTexto("categoria"));
        assertEquals("Enertek", copia.getFormulario().getTexto("marca"));
        assertEquals(original.getImagen(), copia.getFormulario().getTexto("imagen"));
        assertEquals(original.getBusqueda(), copia.getFormulario().getTexto("busqueda"));
        assertEquals("2.75", copia.getFormulario().getTexto("orden"));
        assertEquals(original.getConectores(), copia.getFormulario().getConectores());
        assertEquals(original.getActualizado(), copia.getFormulario().getActualizado());
        assertTrue(copia.getFormulario().isActivo());
        assertEquals(FilaCatalogo.Estado.PUBLICADO, copia.getFormulario().getEstadoEditorial());
        assertEquals(original.getNombre(), copia.getFormulario().original().getNombre());
        assertEquals("operacion-pendiente", copia.getSeleccionToken());
        assertTrue(copia.getFotos().isEmpty());
    }
    @Test public void jsonAntiguoSinImagenesSeLeeConListaVacia() throws Exception {
        ProductoPublico original = new ProductoPublico("01", "Nombre", "busqueda", "Cables", "Marca",
                Arrays.asList("USB-C"), "https://ejemplo.test/foto.webp", "disponible", false, true,
                1.0, new Timestamp(100, 123));
        CatalogoPreparacion p = new CatalogoPreparacion("admin", CatalogoFormularioBorrador.desde(new FilaCatalogo(
                new ProductoMaestroCatalogo("01", "Maestro", true), original, true)));
        CatalogoPreparacionJson codec = new CatalogoPreparacionJson();
        // Reproduce un preparacion.json guardado por la version anterior: sin `imagenes` ni en la raiz ni en `original`.
        org.json.JSONObject antiguo = new org.json.JSONObject(new String(codec.escribir(p), "UTF-8"));
        assertNotNull(antiguo.remove("imagenes"));
        assertNotNull(antiguo.getJSONObject("original").remove("imagenes"));
        CatalogoPreparacion leida = codec.leer(antiguo.toString().getBytes("UTF-8"));
        assertTrue(leida.getFormulario().getImagenes().isEmpty());
        assertTrue(leida.getFormulario().original().getImagenes().isEmpty());
        assertEquals("https://ejemplo.test/foto.webp", leida.getFormulario().getTexto("imagen"));
        assertEquals("Nombre", leida.getFormulario().original().getNombre());
    }
    private static CatalogoFotoPreparacion fotoPrueba(char c) {
        return new CatalogoFotoPreparacion(String.join("", Collections.nCopies(64, String.valueOf(c))));
    }
    @Test public void jsonConservaFotosPublicadasEnOrdenYElAntiguoSinMapaSeLeeVacio() throws Exception {
        CatalogoPreparacion p = nueva();
        p.agregar(fotoPrueba('a')); p.agregar(fotoPrueba('b'));
        java.util.LinkedHashMap<String, String> publicadas = new java.util.LinkedHashMap<>();
        publicadas.put(fotoPrueba('b').getId(), "https://w.test/b.webp");
        publicadas.put(fotoPrueba('a').getId(), "https://w.test/a.webp");
        p.registrarPublicacion(publicadas);
        CatalogoPreparacionJson codec = new CatalogoPreparacionJson();
        CatalogoPreparacion leida = codec.leer(codec.escribir(p));
        assertEquals(publicadas, leida.getFotosPublicadas());
        assertEquals(Arrays.asList(fotoPrueba('b').getId(), fotoPrueba('a').getId()),
                leida.getOrdenPublicado());
        org.json.JSONObject antiguo = new org.json.JSONObject(new String(codec.escribir(p), "UTF-8"));
        assertNotNull(antiguo.remove("publicadas"));
        CatalogoPreparacion sinMapa = codec.leer(antiguo.toString().getBytes("UTF-8"));
        assertTrue(sinMapa.getFotosPublicadas().isEmpty());
        assertEquals(2, sinMapa.getFotos().size());
    }
    @Test public void webpPublicadoTambienAplicaLaOrientacionExif() throws Exception {
        File archivo = new File(raiz, "girada-publicar.jpg");
        Files.write(archivo.toPath(), imagen(Bitmap.CompressFormat.JPEG, Color.RED));
        ExifInterface exif = new ExifInterface(archivo.getAbsolutePath());
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_ROTATE_90)); exif.saveAttributes();
        io(() -> {
            byte[] webp = procesador.comprimirWebp(archivo);
            Bitmap b = android.graphics.BitmapFactory.decodeByteArray(webp, 0, webp.length);
            assertTrue(b.getHeight() > b.getWidth()); b.recycle();
            return null;
        });
    }
    @Test public void corruptaNoSustituyeFotografiaPrivadaValida() throws Exception {
        byte[] png = imagen(Bitmap.CompressFormat.PNG, Color.GREEN);
        io(() -> {
            CatalogoPreparacionRepository r = repo(); CatalogoPreparacion p = nueva();
            p.agregar(r.importar(p, new ByteArrayInputStream(png), () -> true)); r.guardar(p, () -> true);
            assertThrows(IOException.class, () -> r.importar(p, new ByteArrayInputStream(new byte[]{1, 2, 3}), () -> true));
            assertEquals(p.getPrincipal(), repo().cargar(p.getUid(), p.getId()).getPrincipal());
            return null;
        });
    }
    @Test public void miniaturaAcotadaConservaProporcion() throws Exception {
        File archivo = new File(raiz, "foto.png"); Files.write(archivo.toPath(), imagen(Bitmap.CompressFormat.PNG, Color.RED));
        io(() -> {
            assertEquals("catalogo-preparacion-io", Thread.currentThread().getName());
            Bitmap b = procesador.miniatura(archivo);
            assertTrue(b.getWidth() <= 480 && b.getHeight() <= 480);
            assertEquals(2.0, (double) b.getWidth() / b.getHeight(), 0.02); b.recycle();
            return null;
        });
    }
    @Test public void orientacionExifSeCorrige() throws Exception {
        File archivo = new File(raiz, "girada.jpg"); Files.write(archivo.toPath(), imagen(Bitmap.CompressFormat.JPEG, Color.RED));
        ExifInterface exif = new ExifInterface(archivo.getAbsolutePath());
        exif.setAttribute(ExifInterface.TAG_ORIENTATION, Integer.toString(ExifInterface.ORIENTATION_ROTATE_90)); exif.saveAttributes();
        io(() -> { Bitmap b = procesador.miniatura(archivo); assertTrue(b.getHeight() > b.getWidth()); b.recycle(); return null; });
    }
    @Test public void procesamientoEnHiloPrincipalSeRechaza() throws Exception {
        File archivo = new File(raiz, "foto.png"); Files.write(archivo.toPath(), imagen(Bitmap.CompressFormat.PNG, Color.RED));
        AtomicBoolean rechazada = new AtomicBoolean();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            try { procesador.miniatura(archivo); }
            catch (IOException esperado) { rechazada.set(true); }
        });
        assertTrue(rechazada.get());
    }
    @Test public void contratosInterpretanSeleccionCancelacionYAlternativaExcesiva() {
        Uri a = Uri.parse("content://prueba/a"), b = Uri.parse("content://prueba/b"), c = Uri.parse("content://prueba/c"), d = Uri.parse("content://prueba/d");
        ActivityResultContracts.PickVisualMedia una = new ActivityResultContracts.PickVisualMedia();
        assertEquals(a, una.parseResult(Activity.RESULT_OK, new Intent().setData(a)));
        assertNull(una.parseResult(Activity.RESULT_CANCELED, null));
        ClipData datos = ClipData.newRawUri("prueba", a);
        datos.addItem(new ClipData.Item(b)); datos.addItem(new ClipData.Item(c));
        ActivityResultContracts.PickMultipleVisualMedia varias = new ActivityResultContracts.PickMultipleVisualMedia(3);
        Intent resultado = new Intent();
        resultado.setClipData(datos);
        List<Uri> tres = varias.parseResult(Activity.RESULT_OK, resultado);
        assertEquals(3, tres.size());
        assertTrue(varias.parseResult(Activity.RESULT_CANCELED, null).isEmpty());
        datos.addItem(new ClipData.Item(d));
        assertEquals(4, varias.parseResult(Activity.RESULT_OK, resultado).size());
        // El contrato no sustituye la validacion local del maximo, ejercitada en pruebas JVM.
    }
    @Test public void formularioSimplificadoSeInflaConControlesDelCatalogo() {
        Context base = InstrumentationRegistry.getInstrumentation().getTargetContext();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            for (boolean oscuro : new boolean[]{false, true}) {
                for (int anchoDp : new int[]{320, 360, 600, 840}) {
                    for (float escala : new float[]{1f, 1.4f}) {
                        Configuration config = new Configuration(base.getResources().getConfiguration());
                        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                                | (oscuro ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
                        config.screenWidthDp = anchoDp;
                        config.smallestScreenWidthDp = anchoDp;
                        config.fontScale = escala;
                        Context tema = new ContextThemeWrapper(base.createConfigurationContext(config), R.style.Theme_WPFacturacion_NoActionBar);
                        LayoutInflater inflater = LayoutInflater.from(tema);
                        View formulario = inflater.inflate(R.layout.activity_editar_producto_publico, null);
                        assertNotNull(formulario.findViewById(R.id.catalogo_preparacion_guardar));
                        assertNotNull(formulario.findViewById(R.id.catalogo_form_categoria));
                        // Reproduce el contrato de findViewById sin abrir la Activity contra Firebase.
                        String[] campos = {"disponible", "destacado", "guardar", "fotos"};
                        int[] vistas = {R.id.catalogo_preparacion_disponible, R.id.catalogo_form_destacado,
                                R.id.catalogo_preparacion_guardar, R.id.catalogo_preparacion_fotos};
                        try {
                            for (int i = 0; i < campos.length; i++) {
                                assertTrue("Tipo de vista incompatible: " + campos[i], EditarProductoPublicoActivity.class
                                        .getDeclaredField(campos[i]).getType().isInstance(formulario.findViewById(vistas[i])));
                            }
                        } catch (ReflectiveOperationException e) { throw new AssertionError(e); }
                        View contenido = formulario.findViewById(R.id.catalogo_form_raiz);
                        float densidad = tema.getResources().getDisplayMetrics().density;
                        contenido.setPadding(0, Math.round(24 * densidad), 0, Math.round(32 * densidad));
                        formulario.measure(View.MeasureSpec.makeMeasureSpec(Math.round(anchoDp * densidad), View.MeasureSpec.EXACTLY),
                                View.MeasureSpec.makeMeasureSpec(Math.round(640 * densidad), View.MeasureSpec.EXACTLY));
                        formulario.layout(0, 0, formulario.getMeasuredWidth(), formulario.getMeasuredHeight());
                        View ancla = formulario.findViewById(R.id.catalogo_ux_snackbar_ancla);
                        assertTrue(ancla.getBottom() <= contenido.getHeight() - contenido.getPaddingBottom());

                        CatalogoGaleriaLayout galeria = formulario.findViewById(R.id.catalogo_preparacion_fotos);
                        for (int cantidad : new int[]{1, 3}) {
                            galeria.removeAllViews();
                            for (int i = 0; i < cantidad; i++) {
                                View foto = inflater.inflate(R.layout.item_catalogo_foto_preparacion, galeria, false);
                                ImageView imagen = foto.findViewById(R.id.catalogo_foto_imagen);
                                assertEquals(ImageView.ScaleType.CENTER_CROP, imagen.getScaleType());
                                assertNotNull(foto.findViewById(R.id.catalogo_foto_menu));
                                // Las acciones son items del menu, ya no botones debajo de cada foto.
                                assertNull(foto.findViewById(R.id.catalogo_foto_principal));
                                assertNull(foto.findViewById(R.id.catalogo_foto_sustituir));
                                galeria.addView(foto);
                            }
                            if (cantidad < 3) galeria.addView(inflater.inflate(R.layout.item_catalogo_agregar_foto, galeria, false));
                            int ancho = Math.round((anchoDp - 48) * densidad);
                            galeria.measure(View.MeasureSpec.makeMeasureSpec(ancho, View.MeasureSpec.EXACTLY),
                                    View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
                            galeria.layout(0, 0, ancho, galeria.getMeasuredHeight());
                            assertEquals(cantidad < 3 ? 2 : 3, galeria.getChildCount());
                            int maximo = tema.getResources().getDimensionPixelSize(R.dimen.catalogo_ux_foto_max);
                            int gap = tema.getResources().getDimensionPixelSize(R.dimen.catalogo_ux_galeria_gap);
                            assertTrue(galeria.getHeight() <= 2 * maximo + gap);
                            for (int i = 0; i < galeria.getChildCount(); i++) {
                                View tarjeta = galeria.getChildAt(i);
                                assertEquals(tarjeta.getWidth(), tarjeta.getHeight());
                                assertTrue(tarjeta.getWidth() <= maximo);
                                assertTrue(tarjeta.getWidth() >= Math.round(48 * densidad));
                                assertTrue(tarjeta.getLeft() >= 0 && tarjeta.getRight() <= ancho);
                                for (int j = 0; j < i; j++) {
                                    View otra = galeria.getChildAt(j);
                                    assertTrue(tarjeta.getLeft() >= otra.getRight() || otra.getLeft() >= tarjeta.getRight()
                                            || tarjeta.getTop() >= otra.getBottom() || otra.getTop() >= tarjeta.getBottom());
                                }
                            }
                        }
                    }
                }
            }
        });
    }
    @Test public void jsonDesconocidoODanadoSeRechaza() {
        CatalogoPreparacionJson codec = new CatalogoPreparacionJson();
        assertThrows(IOException.class, () -> codec.leer("{\"version\":2}".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        assertThrows(IOException.class, () -> codec.leer("datos rotos".getBytes(java.nio.charset.StandardCharsets.UTF_8)));
    }
}
