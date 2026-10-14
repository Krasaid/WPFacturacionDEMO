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
 * Publica una preparacion local: sube las fotos al Worker y escribe catalogo_publico/{id} (11 campos exactos de las reglas).
 * Bloqueante: usar en CatalogoTrabajoLocal.IO. No toca precios ni stock.
 * Las fotos se identifican por hash, asi que {@code subidas} permite reintentar sin resubir.
 */
public final class CatalogoPublicador {
    public interface Progreso { void paso(String descripcion); }

    public static final class Resultado {
        public final String imagenPrincipal;
        public final List<String> imagenes;
        Resultado(String imagenPrincipal, List<String> imagenes) {
            this.imagenPrincipal = imagenPrincipal;
            this.imagenes = imagenes;
        }
    }

    private final FirebaseFirestore firestore;
    private final CatalogoPreparacionRepository repositorio;
    private final CatalogoImagenProcesador imagenes;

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

        // El esquema de reglas solo admite `imagen` (una URL): se publica unicamente la foto principal.
        CatalogoFotoPreparacion principal = null;
        for (CatalogoFotoPreparacion foto : p.getFotos()) if (foto.getId().equals(p.getPrincipal())) principal = foto;
        if (principal == null) throw new IOException("Falta la foto principal");
        comprobar(permitido);
        progreso.paso("Subiendo foto");
        String urlPrincipal = subidas.get(principal.getId());
        if (urlPrincipal == null) {
            byte[] webp = imagenes.comprimirWebp(repositorio.archivo(p, principal));
            urlPrincipal = CatalogoWorkerClient.subirFoto(p.getId(), webp).url;
            subidas.put(principal.getId(), urlPrincipal);
        }
        List<String> finales = new ArrayList<>();
        finales.add(urlPrincipal);

        comprobar(permitido);
        progreso.paso("Guardando en el catalogo");
        Map<String, Object> doc = new HashMap<>();
        doc.put("nombre", f.getTexto("nombre").trim());
        doc.put("busqueda", normalizar(f.getTexto("nombre") + " " + f.getTexto("marca") + " " + p.getId()));
        doc.put("categoria", f.getTexto("categoria"));
        doc.put("marca", f.getTexto("marca").trim());
        doc.put("conectores", f.getConectores());
        doc.put("imagen", finales.get(0));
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

        // Si la portada anterior era nuestra y ya no se usa, se limpia. Si falla solo queda huerfana.
        String anterior = f.getTexto("imagen");
        if (CatalogoWorkerClient.keyDesdeUrl(anterior) != null && !finales.contains(anterior)) {
            progreso.paso("Limpiando fotos anteriores");
            try { CatalogoWorkerClient.borrarFotosPorUrl(java.util.Collections.singletonList(anterior)); }
            catch (IOException ignorada) { /* no afecta la web */ }
        }
        return new Resultado(finales.get(0), finales);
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

    private static String normalizar(String s) {
        return Normalizer.normalize(s, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT).trim();
    }
}
