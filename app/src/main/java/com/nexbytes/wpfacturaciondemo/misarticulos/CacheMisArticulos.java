package com.nexbytes.wpfacturaciondemo.misarticulos;

import android.content.Context;
import android.util.AtomicFile;
import android.util.Log;

import com.nexbytes.wpfacturaciondemo.util.Config;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Días y meses cerrados de un vendedor, guardados en el teléfono para no volver a pedirlos
 * (filesDir/mis_articulos/{uid}.json). Una venta solo se anula el mismo día, así que un día o un
 * mes que ya terminó no cambia. Escritura atómica: si la app se cierra a mitad, queda el archivo
 * anterior. Si el archivo no se puede leer, se trata como vacío y se vuelve a consultar todo.
 * Hacer las lecturas y escrituras fuera del hilo principal.
 */
final class CacheMisArticulos {

    private static final int VERSION = 1;
    private static final String CARPETA = "mis_articulos";

    static final class Datos {
        final Map<String, ResumenArticulos.Dia> dias = new HashMap<>();
        final Map<String, ResumenAnio.Mes> meses = new HashMap<>();
    }

    private final AtomicFile archivo;

    CacheMisArticulos(Context context, String uid) {
        File carpeta = new File(context.getFilesDir(), CARPETA);
        // Los uid de Firebase son alfanuméricos; por si acaso, nada que salga de la carpeta
        this.archivo = new AtomicFile(new File(carpeta, uid.replaceAll("[^A-Za-z0-9_-]", "_") + ".json"));
    }

    synchronized Datos leer() {
        Datos datos = new Datos();
        if (!archivo.getBaseFile().exists()) return datos;
        try {
            JSONObject raiz = new JSONObject(new String(archivo.readFully(), StandardCharsets.UTF_8));
            if (raiz.optInt("version") != VERSION) return datos;

            JSONObject dias = raiz.optJSONObject("dias");
            if (dias != null) {
                for (Iterator<String> it = dias.keys(); it.hasNext(); ) {
                    String fecha = it.next();
                    datos.dias.put(fecha, diaDesde(fecha, dias.getJSONObject(fecha)));
                }
            }
            JSONObject meses = raiz.optJSONObject("meses");
            if (meses != null) {
                for (Iterator<String> it = meses.keys(); it.hasNext(); ) {
                    String clave = it.next();
                    JSONObject m = meses.getJSONObject(clave);
                    datos.meses.put(clave, new ResumenAnio.Mes(clave, m.getLong("articulos"),
                            m.getLong("tickets"), m.getDouble("total"), m.getDouble("ganancia")));
                }
            }
        } catch (IOException | JSONException e) {
            if (Config.DEBUG) Log.e("WP_MIS_ARTICULOS", "Caché ilegible, se ignora", e);
            return new Datos();
        }
        return datos;
    }

    /** Agrega días y meses cerrados a lo ya guardado. */
    synchronized void guardar(Map<String, ResumenArticulos.Dia> diasNuevos, Map<String, ResumenAnio.Mes> mesesNuevos) {
        if (diasNuevos.isEmpty() && mesesNuevos.isEmpty()) return;
        Datos datos = leer();
        datos.dias.putAll(diasNuevos);
        datos.meses.putAll(mesesNuevos);

        FileOutputStream salida = null;
        try {
            JSONObject raiz = new JSONObject();
            raiz.put("version", VERSION);
            JSONObject dias = new JSONObject();
            for (ResumenArticulos.Dia d : datos.dias.values()) dias.put(d.getFecha(), diaAJson(d));
            raiz.put("dias", dias);
            JSONObject meses = new JSONObject();
            for (ResumenAnio.Mes m : datos.meses.values()) {
                meses.put(m.getClave(), new JSONObject()
                        .put("articulos", m.getArticulos())
                        .put("tickets", m.getTickets())
                        .put("total", m.getTotal())
                        .put("ganancia", m.getGanancia()));
            }
            raiz.put("meses", meses);

            File carpeta = archivo.getBaseFile().getParentFile();
            if (carpeta != null && !carpeta.exists() && !carpeta.mkdirs()) throw new IOException("No se pudo crear " + carpeta);
            salida = archivo.startWrite();
            salida.write(raiz.toString().getBytes(StandardCharsets.UTF_8));
            archivo.finishWrite(salida);
        } catch (IOException | JSONException e) {
            if (salida != null) archivo.failWrite(salida);
            if (Config.DEBUG) Log.e("WP_MIS_ARTICULOS", "No se pudo guardar la caché", e);
        }
    }

    private static JSONObject diaAJson(ResumenArticulos.Dia d) throws JSONException {
        JSONArray productos = new JSONArray();
        for (ResumenArticulos.Producto p : d.getProductos()) {
            productos.put(new JSONObject()
                    .put("sku", p.getSku())
                    .put("nombre", p.getNombre())
                    .put("unidades", p.getUnidades())
                    .put("total", p.getTotal())
                    .put("ganancia", p.getGanancia()));
        }
        return new JSONObject().put("tickets", d.getTickets()).put("productos", productos);
    }

    private static ResumenArticulos.Dia diaDesde(String fecha, JSONObject json) throws JSONException {
        Map<String, ResumenArticulos.Producto> productos = new LinkedHashMap<>();
        JSONArray lista = json.getJSONArray("productos");
        for (int i = 0; i < lista.length(); i++) {
            JSONObject p = lista.getJSONObject(i);
            String sku = p.getString("sku");
            productos.put(sku, new ResumenArticulos.Producto(sku, p.optString("nombre", sku),
                    p.getLong("unidades"), p.getDouble("total"), p.getDouble("ganancia")));
        }
        return new ResumenArticulos.Dia(fecha, json.getLong("tickets"), productos);
    }
}
