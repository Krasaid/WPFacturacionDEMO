package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** JSON privado versionado. No reutiliza serializacion automatica de documentos Firestore. */
public final class CatalogoPreparacionJson implements CatalogoPreparacionRepository.Codec {
    private static final String[] TEXTOS = {"nombre", "busqueda", "categoria", "marca", "imagen", "disponibilidad", "orden"};
    @Override public byte[] escribir(CatalogoPreparacion p) throws IOException {
        try {
            CatalogoFormularioBorrador f = p.getFormulario();
            ProductoPublico o = f.original();
            JSONObject original = new JSONObject().put("nombre", o.getNombre()).put("busqueda", o.getBusqueda())
                    .put("categoria", o.getCategoria()).put("marca", o.getMarca())
                    .put("conectores", new JSONArray(o.getConectores())).put("imagen", o.getImagen()).put("imagenes", new JSONArray(o.getImagenes()))
                    .put("disponibilidad", o.getDisponibilidad()).put("destacado", o.isDestacado())
                    .put("activo", o.isActivo()).put("orden", o.getOrden())
                    .put("segundos", o.getActualizado() == null ? JSONObject.NULL : o.getActualizado().getSeconds())
                    .put("nanos", o.getActualizado() == null ? 0 : o.getActualizado().getNanoseconds());
            JSONObject textos = new JSONObject();
            for (String clave : TEXTOS) textos.put(clave, f.getTexto(clave));
            JSONArray fotos = new JSONArray();
            for (CatalogoFotoPreparacion foto : p.getFotos()) fotos.put(foto.getId());
            // Fotos publicadas en orden: [{"id": hash local, "url": URL publicada}, ...]
            JSONArray publicadas = new JSONArray();
            for (Map.Entry<String, String> e : p.getFotosPublicadas().entrySet()) {
                publicadas.put(new JSONObject().put("id", e.getKey()).put("url", e.getValue()));
            }
            return new JSONObject().put("version", 1).put("uid", p.getUid()).put("id", p.getId())
                    .put("original", original).put("remoto", f.getEstadoEditorial().name())
                    .put("textos", textos).put("conectores", new JSONArray(f.getConectores()))
                    .put("destacado", f.isDestacado()).put("imagenes", new JSONArray(f.getImagenes())).put("fotos", fotos).put("publicadas", publicadas)
                    .put("principal", nulo(p.getPrincipal())).put("modificado", p.getModificado())
                    .put("seleccion", nulo(p.getSeleccionToken())).put("sustitucion", nulo(p.getSustitucion()))
                    .toString().getBytes(StandardCharsets.UTF_8);
        } catch (JSONException | RuntimeException e) { throw new IOException("No se pudo codificar la preparacion", e); }
    }
    @Override public CatalogoPreparacion leer(byte[] datos) throws IOException {
        try {
            JSONObject j = new JSONObject(new String(datos, StandardCharsets.UTF_8));
            if (j.getInt("version") != 1) throw new IOException("Version local no compatible");
            JSONObject o = j.getJSONObject("original");
            Timestamp fecha = o.isNull("segundos") ? null : new Timestamp(o.getLong("segundos"), o.getInt("nanos"));
            ProductoPublico original = new ProductoPublico(j.getString("id"), o.getString("nombre"), o.getString("busqueda"),
                    o.getString("categoria"), o.getString("marca"), lista(o.getJSONArray("conectores")),
                    o.getString("imagen"), o.has("imagenes") ? lista(o.getJSONArray("imagenes")) : null,
                    o.getString("disponibilidad"), o.getBoolean("destacado"),
                    o.getBoolean("activo"), o.getDouble("orden"), fecha);
            CatalogoFormularioBorrador f = CatalogoFormularioBorrador.restaurar(original,
                    FilaCatalogo.Estado.valueOf(j.getString("remoto")));
            JSONObject textos = j.getJSONObject("textos");
            for (String clave : TEXTOS) f.editarTexto(clave, textos.getString(clave));
            // Los conectores ocultos se conservan literalmente; nunca se regeneran desde el nombre.
            List<String> conectores = lista(j.getJSONArray("conectores"));
            while (!f.getConectores().isEmpty()) f.quitarConector(0);
            for (String conector : conectores) f.agregarConector(conector);
            f.editarDestacado(j.getBoolean("destacado"));
            if (j.has("imagenes")) f.establecerImagenes(lista(j.getJSONArray("imagenes")));
            CatalogoPreparacion p = new CatalogoPreparacion(j.getString("uid"), f);
            JSONArray fotos = j.getJSONArray("fotos");
            if (fotos.length() > 3) throw new IOException("Demasiadas fotografias");
            for (int i = 0; i < fotos.length(); i++) {
                CatalogoFotoPreparacion foto = new CatalogoFotoPreparacion(fotos.getString(i));
                if (p.contiene(foto.getId())) throw new IOException("Fotografia duplicada");
                p.agregar(foto);
            }
            if (!j.isNull("principal")) p.elegirPrincipal(j.getString("principal"));
            else if (!p.getFotos().isEmpty()) throw new IOException("Principal ausente");
            // Lectura tolerante: los archivos anteriores no tienen "publicadas" (= no se sabe que se publico).
            JSONArray publicadas = j.optJSONArray("publicadas");
            if (publicadas != null) {
                Map<String, String> mapa = new LinkedHashMap<>();
                for (int i = 0; i < publicadas.length(); i++) {
                    JSONObject e = publicadas.optJSONObject(i);
                    String idFoto = e == null ? null : e.optString("id", null);
                    String url = e == null ? null : e.optString("url", null);
                    if (idFoto != null && !idFoto.isEmpty() && url != null && !url.isEmpty()) mapa.put(idFoto, url);
                }
                p.registrarPublicacion(mapa);
            }
            p.setModificado(j.getLong("modificado"));
            if (!j.isNull("seleccion")) p.iniciarSeleccion(j.getString("seleccion"),
                    j.isNull("sustitucion") ? null : j.getString("sustitucion"));
            return p;
        } catch (JSONException | RuntimeException e) { throw new IOException("Preparacion local danada", e); }
    }
    private static Object nulo(String valor) { return valor == null ? JSONObject.NULL : valor; }
    private static List<String> lista(JSONArray array) throws JSONException {
        List<String> valores = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) valores.add(array.getString(i));
        return valores;
    }
}
