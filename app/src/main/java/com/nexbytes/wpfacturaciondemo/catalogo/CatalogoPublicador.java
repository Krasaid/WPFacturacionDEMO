package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.firestore.FieldValue;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.SetOptions;

import java.io.IOException;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.BooleanSupplier;

/**
 * Publica una preparacion local: sube las fotos al Worker y escribe catalogo_publico/{id} (12 campos; las reglas deben aceptar `imagenes`).
 * Bloqueante: usar en CatalogoTrabajoLocal.IO. No toca precios ni stock.
 * Las fotos se identifican por hash, asi que {@code subidas} permite reintentar sin resubir.
 */
public final class CatalogoPublicador {
    public interface Progreso { void paso(String descripcion); }

    public static final class Resultado {
        public final String imagenPrincipal;
        public final List<String> imagenes;
        /** idFotoLocal -> URL publicada, en el orden publicado (portada primero). */
        public final Map<String, String> fotosPublicadas;
        Resultado(String imagenPrincipal, List<String> imagenes, Map<String, String> fotosPublicadas) {
            this.imagenPrincipal = imagenPrincipal;
            this.imagenes = imagenes;
            this.fotosPublicadas = fotosPublicadas;
        }
    }

    private final FirebaseFirestore firestore;
    private final CatalogoPreparacionRepository repositorio;
    private final CatalogoImagenProcesador imagenes;

    /** Solo para despublicar: no necesita disco ni procesado de imagenes. */
    public CatalogoPublicador(FirebaseFirestore firestore) { this(firestore, null, null); }

    public CatalogoPublicador(FirebaseFirestore firestore, CatalogoPreparacionRepository repositorio,
                              CatalogoImagenProcesador imagenes) {
        this.firestore = firestore;
        this.repositorio = repositorio;
        this.imagenes = imagenes;
    }

    /** @param subidas id de foto privada -> URL ya subida; se completa a medida que se sube. */
    public Resultado publicar(CatalogoPreparacion p, Map<String, String> subidas,
                              BooleanSupplier permitido, Progreso progreso) throws IOException {
        CatalogoFormularioBorrador f = p.getFormulario();
        if (CatalogoPreparacionValidador.estado(p, repositorio.verificarFotos(p)) != CatalogoPreparacionValidador.Estado.PREPARADO) {
            throw new IOException("La preparacion esta incompleta");
        }

        // Principal primero, luego el resto en el orden de la pantalla (max. 3).
        List<CatalogoFotoPreparacion> ordenFotos = p.getFotosEnOrdenDePublicacion();
        if (ordenFotos.isEmpty() || !ordenFotos.get(0).getId().equals(p.getPrincipal())) {
            throw new IOException("Falta la foto principal");
        }
        List<String> finales = new ArrayList<>();
        Map<String, String> publicadas = new java.util.LinkedHashMap<>();
        for (int i = 0; i < ordenFotos.size(); i++) {
            CatalogoFotoPreparacion foto = ordenFotos.get(i);
            comprobar(permitido);
            progreso.paso("Subiendo foto " + (i + 1) + " de " + ordenFotos.size());
            String url = subidas.get(foto.getId());
            if (url == null) {
                byte[] webp = imagenes.comprimirWebp(repositorio.archivo(p, foto));
                url = CatalogoWorkerClient.subirFoto(p.getId(), webp).url;
                subidas.put(foto.getId(), url);
            }
            finales.add(url);
            publicadas.put(foto.getId(), url);
        }

        comprobar(permitido);
        progreso.paso("Guardando en el catalogo");
        Map<String, Object> doc = new HashMap<>();
        doc.put("nombre", f.getTexto("nombre").trim());
        doc.put("busqueda", construirBusqueda(f.getTexto("nombre"), f.getTexto("marca"),
                f.getTexto("categoria"), f.getConectores(), p.getId()));
        doc.put("categoria", f.getTexto("categoria"));
        doc.put("marca", f.getTexto("marca").trim());
        doc.put("conectores", f.getConectores());
        doc.put("imagen", finales.get(0));
        doc.put("imagenes", finales);
        doc.put("disponibilidad", f.getTexto("disponibilidad"));
        doc.put("destacado", f.isDestacado());
        doc.put("activo", true);
        doc.put("orden", orden(f));
        doc.put("actualizado", FieldValue.serverTimestamp());
        try {
            Tasks.await(firestore.collection("catalogo_publico").document(p.getId())
                    .set(doc, SetOptions.merge()), 20, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("No se pudo guardar en el catalogo", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Operacion interrumpida", e);
        }

        // Borra las fotos publicadas antes que ya no se usan. Si falla solo quedan huerfanas.
        java.util.Set<String> anteriores = new java.util.LinkedHashSet<>(f.getImagenes());
        String portadaPrevia = f.getTexto("imagen");
        if (portadaPrevia != null && !portadaPrevia.isEmpty()) anteriores.add(portadaPrevia);
        anteriores.removeAll(finales);
        List<String> borrar = new ArrayList<>();
        for (String url : anteriores) if (CatalogoWorkerClient.keyDesdeUrl(url) != null) borrar.add(url);
        if (!borrar.isEmpty()) {
            progreso.paso("Limpiando fotos anteriores");
            try { CatalogoWorkerClient.borrarFotosPorUrl(borrar); }
            catch (IOException ignorada) { /* no afecta la web */ }
        }
        return new Resultado(finales.get(0), finales, publicadas);
    }

    /** Oculta el producto de la web (activo=false) sin borrar el documento ni sus fotos. */
    public void despublicar(String id) throws IOException {
        Map<String, Object> cambios = new HashMap<>();
        cambios.put("activo", false);
        cambios.put("actualizado", FieldValue.serverTimestamp());
        try {
            Tasks.await(firestore.collection("catalogo_publico").document(id)
                    .update(cambios), 20, TimeUnit.SECONDS);
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("No se pudo despublicar", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Operacion interrumpida", e);
        }
    }

    private static double orden(CatalogoFormularioBorrador f) {
        try { return Double.parseDouble(f.getTexto("orden").replace(',', '.')); }
        catch (NumberFormatException e) { return 0.0; }
    }

    private static void comprobar(BooleanSupplier permitido) throws IOException {
        if (Thread.currentThread().isInterrupted() || !permitido.getAsBoolean()) {
            throw new IOException("Operacion interrumpida o sesion cambiada");
        }
    }

    static final int MAX_BUSQUEDA = 300;

    /** Texto de busqueda: sin acentos, en minusculas, sin palabras repetidas y de hasta 300 caracteres. */
    static String construirBusqueda(String nombre, String marca, String categoria,
                                    List<String> conectores, String id) {
        StringBuilder bruto = new StringBuilder();
        bruto.append(nombre).append(' ').append(marca).append(' ').append(categoria);
        if (conectores != null) for (String conector : conectores) bruto.append(' ').append(conector);
        bruto.append(' ').append(id);
        java.util.Set<String> palabras = new java.util.LinkedHashSet<>();
        for (String palabra : normalizar(bruto.toString()).split("\\s+")) {
            if (!palabra.isEmpty()) palabras.add(palabra);
        }
        String texto = String.join(" ", palabras);
        return texto.length() <= MAX_BUSQUEDA ? texto : texto.substring(0, MAX_BUSQUEDA).trim();
    }

    static String normalizar(String s) {
        return Normalizer.normalize(s == null ? "" : s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
