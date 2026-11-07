package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.android.gms.tasks.Tasks;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.nexbytes.wpfacturaciondemo.BuildConfig;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/** Habla con el Worker de Cloudflare. Metodos bloqueantes: usar solo en hilo de fondo. */
public final class CatalogoWorkerClient {
    private static final String WORKER_URL = "https://enertek-catalogo-api.facturawp2026.workers.dev";
    public static final String PUBLIC_BASE_URL = "https://pub-57fccd98f596467aa4642802b7f42e52.r2.dev";

    private CatalogoWorkerClient() { }

    public static final class Subida {
        public final String key, url;
        Subida(String key, String url) { this.key = key; this.url = url; }
    }

    public static final class HttpException extends IOException {
        public final int codigo;
        HttpException(int codigo, String cuerpo) {
            super("HTTP " + codigo + ": " + cuerpo);
            this.codigo = codigo;
        }
    }

    public static Subida subirFoto(String idProducto, byte[] webp) throws IOException {
        String ruta = "/upload?id=" + URLEncoder.encode(idProducto, "UTF-8");
        String respuesta;
        try {
            respuesta = enviar(ruta, "image/webp", webp, token(false));
        } catch (HttpException e) {
            if (e.codigo != 401) throw e;
            respuesta = enviar(ruta, "image/webp", webp, token(true)); // token vencido: refrescar
        }
        try {
            JSONObject json = new JSONObject(respuesta);
            String url = json.getString("url");
            if (keyDesdeUrl(url) == null) throw new IOException("URL fuera del almacenamiento publico");
            return new Subida(json.getString("key"), url);
        } catch (JSONException e) {
            throw new IOException("Respuesta invalida del servidor", e);
        }
    }

    public static void borrarFotosPorUrl(List<String> urls) throws IOException {
        if (urls == null || urls.isEmpty()) return;
        List<String> keys = new ArrayList<>();
        for (String u : urls) {
            String k = keyDesdeUrl(u);
            if (k != null) keys.add(k);
        }
        if (keys.isEmpty()) return;
        byte[] cuerpo;
        try {
            cuerpo = new JSONObject().put("keys", new JSONArray(keys)).toString().getBytes(StandardCharsets.UTF_8);
        } catch (JSONException e) {
            throw new IOException(e);
        }
        try {
            enviar("/delete", "application/json", cuerpo, token(false));
        } catch (HttpException e) {
            if (e.codigo != 401) throw e;
            enviar("/delete", "application/json", cuerpo, token(true));
        }
    }

    /** Null si la URL no pertenece a nuestro almacenamiento (p. ej. imagenes antiguas de otro origen). */
    public static String keyDesdeUrl(String url) {
        if (url == null || !url.startsWith(PUBLIC_BASE_URL + "/")) return null;
        return url.substring(PUBLIC_BASE_URL.length() + 1);
    }

    private static String token(boolean forzar) throws IOException {
        FirebaseUser u = FirebaseAuth.getInstance().getCurrentUser();
        if (u == null) throw new IOException("No hay sesion iniciada");
        try {
            return Tasks.await(u.getIdToken(forzar), 15, TimeUnit.SECONDS).getToken();
        } catch (ExecutionException | TimeoutException e) {
            throw new IOException("No se pudo obtener el token de sesion", e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Operacion interrumpida", e);
        }
    }

    private static String enviar(String ruta, String tipo, byte[] cuerpo, String token) throws IOException {
        // El Worker es producción y no tiene emulador
        if (BuildConfig.USAR_EMULADOR) throw new IOException("El catalogo web no esta disponible en modo prueba");
        HttpURLConnection c = (HttpURLConnection) new URL(WORKER_URL + ruta).openConnection();
        try {
            c.setRequestMethod("POST");
            c.setConnectTimeout(15000);
            c.setReadTimeout(30000);
            c.setDoOutput(true);
            c.setFixedLengthStreamingMode(cuerpo.length);
            c.setRequestProperty("Authorization", "Bearer " + token);
            c.setRequestProperty("Content-Type", tipo);
            try (OutputStream os = c.getOutputStream()) { os.write(cuerpo); }
            int codigo = c.getResponseCode();
            boolean ok = codigo >= 200 && codigo < 300;
            String respuesta = leer(ok ? c.getInputStream() : c.getErrorStream());
            if (!ok) throw new HttpException(codigo, respuesta);
            return respuesta;
        } finally {
            c.disconnect();
        }
    }

    private static String leer(InputStream is) throws IOException {
        if (is == null) return "";
        try (InputStream in = is; ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buf = new byte[4096];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toString("UTF-8");
        }
    }
}
