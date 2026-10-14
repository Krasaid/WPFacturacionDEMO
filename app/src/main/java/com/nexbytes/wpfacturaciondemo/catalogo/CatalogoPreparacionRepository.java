package com.nexbytes.wpfacturaciondemo.catalogo;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/** Solo disco privado. Sin Context de Activity, Firebase, red ni borrado de fotos referenciadas.
 * Usar en el ejecutor serial del catalogo; los metodos tambien se serializan por instancia.
 * Fotos inmutables por contenido, JSON atomico y una version anterior para recuperacion.
 */
public final class CatalogoPreparacionRepository {
    public interface Codec {
        byte[] escribir(CatalogoPreparacion p) throws IOException;
        CatalogoPreparacion leer(byte[] datos) throws IOException;
    }
    public interface Verificador { void verificar(File foto) throws IOException; }
    public interface Escritura { void escribir(File destino, byte[] datos) throws IOException; }
    public interface Espacio { long disponible(File directorio); }
    private static final long MAX_FOTO = 64L * 1024 * 1024;
    private static final int MAX_JSON = 2 * 1024 * 1024;
    private final File raiz;
    private final Codec codec;
    private final Verificador verificador;
    private final Escritura escritura;
    private final Espacio espacio;

    public CatalogoPreparacionRepository(File raiz, Codec codec, Verificador verificador) {
        this(raiz, codec, verificador, null, File::getUsableSpace);
    }
    public CatalogoPreparacionRepository(File raiz, Codec codec, Verificador verificador, Escritura escritura, Espacio espacio) {
        this.raiz = raiz;
        this.codec = codec;
        this.verificador = verificador;
        this.escritura = escritura;
        this.espacio = espacio;
    }
    public File directorio(String uid, String id) throws IOException {
        if (uid == null || uid.isEmpty() || !CatalogoFormularioLectura.idValido(id)) throw new IOException("Identidad invalida");
        // Hash con longitud acotada: admite IDs Unicode largos sin usarlos como segmentos de ruta.
        File dir = new File(new File(raiz, hash(uid.getBytes(StandardCharsets.UTF_8))), hash(id.getBytes(StandardCharsets.UTF_8)));
        if (!dir.getCanonicalPath().startsWith(raiz.getCanonicalPath() + File.separator)) throw new IOException("Ruta invalida");
        return dir;
    }
    public File archivo(CatalogoPreparacion p, CatalogoFotoPreparacion foto) throws IOException {
        return new File(new File(directorio(p.getUid(), p.getId()), "fotos"), foto.getArchivo());
    }
    public synchronized CatalogoPreparacion cargar(String uid, String id) throws IOException {
        File dir = directorio(uid, id);
        File actual = new File(dir, "preparacion.json"), anterior = new File(dir, "anterior.json");
        if (!actual.exists() && !anterior.exists()) return null;
        IOException fallo;
        try { return leerValida(actual, uid, id); }
        catch (IOException e) { fallo = e; }
        try { return leerValida(anterior, uid, id); }
        catch (IOException e) { fallo.addSuppressed(e); throw fallo; }
    }
    private CatalogoPreparacion leerValida(File archivo, String uid, String id) throws IOException {
        if (!archivo.isFile() || archivo.length() > MAX_JSON) throw new IOException("Metadatos no disponibles");
        CatalogoPreparacion p = codec.leer(Files.readAllBytes(archivo.toPath()));
        if (!uid.equals(p.getUid()) || !id.equals(p.getId())) throw new IOException("Identidad de preparacion diferente");
        verificarFotos(p);
        return p;
    }
    public synchronized Set<String> verificarFotos(CatalogoPreparacion p) throws IOException {
        Set<String> validas = new HashSet<>();
        for (CatalogoFotoPreparacion foto : p.getFotos()) {
            File archivo = archivo(p, foto);
            if (!archivo.isFile() || archivo.length() == 0 || archivo.length() > MAX_FOTO
                    || !foto.getId().equals(hashArchivo(archivo))) throw new IOException("Fotografia privada no disponible");
            verificador.verificar(archivo);
            validas.add(foto.getId());
        }
        if (validas.size() != p.getFotos().size() || validas.size() > 3
                || (!validas.isEmpty() && !validas.contains(p.getPrincipal()))
                || (validas.isEmpty() && p.getPrincipal() != null)) throw new IOException("Principal invalida");
        return validas;
    }

    public static final class Resumen {
        private final String id;
        private final CatalogoPreparacion preparacion;
        private final Exception error;

        public Resumen(String id, CatalogoPreparacion preparacion, Exception error) {
            this.id = id;
            this.preparacion = preparacion;
            this.error = error;
        }

        public String getId() { return id; }
        public CatalogoPreparacion getPreparacion() { return preparacion; }
        public Exception getError() { return error; }
    }

    public synchronized List<Resumen> listarResumenes(String uid) throws IOException {
        if (uid == null || uid.isEmpty()) throw new IOException("Identidad invalida");
        File dirUid = new File(raiz, hash(uid.getBytes(StandardCharsets.UTF_8)));
        List<Resumen> lista = new ArrayList<>();
        if (!dirUid.exists() || !dirUid.isDirectory()) return lista;
        File[] subdirs = dirUid.listFiles(File::isDirectory);
        if (subdirs == null) return lista;
        for (File subdir : subdirs) {
            File actual = new File(subdir, "preparacion.json");
            File anterior = new File(subdir, "anterior.json");
            if (!actual.exists() && !anterior.exists()) continue;

            CatalogoPreparacion p = null;
            Exception error = null;
            String id = null;

            try {
                if (actual.exists()) {
                    p = leerSinId(actual, uid);
                    id = p.getId();
                    verificarFotos(p);
                } else if (anterior.exists()) {
                    p = leerSinId(anterior, uid);
                    id = p.getId();
                    verificarFotos(p);
                }
            } catch (IOException e) {
                error = e;
                if (p != null) id = p.getId();
            }

            if (id != null) {
                lista.add(new Resumen(id, error == null ? p : null, error));
            }
        }
        return lista;
    }

    private CatalogoPreparacion leerSinId(File archivo, String uid) throws IOException {
        if (!archivo.isFile() || archivo.length() > MAX_JSON) throw new IOException("Metadatos no disponibles");
        CatalogoPreparacion p = codec.leer(Files.readAllBytes(archivo.toPath()));
        if (!uid.equals(p.getUid())) throw new IOException("Identidad de preparacion diferente");
        return p;
    }

    public synchronized CatalogoPreparacion guardar(CatalogoPreparacion p, BooleanSupplier permitido) throws IOException {
        comprobar(permitido);
        verificarFotos(p);
        CatalogoPreparacion copia = p.copiar();
        copia.setModificado(System.currentTimeMillis());
        byte[] datos = codec.escribir(copia);
        if (datos.length > MAX_JSON) throw new IOException("Preparacion demasiado grande");
        File dir = directorio(p.getUid(), p.getId());
        crear(dir);
        if (espacio.disponible(dir) < datos.length * 3L + 65536) throw new IOException("Espacio insuficiente");
        File actual = new File(dir, "preparacion.json");
        if (actual.exists()) {
            byte[] previa = null;
            try { leerValida(actual, p.getUid(), p.getId()); previa = Files.readAllBytes(actual.toPath()); }
            catch (IOException ignorada) { /* Conservar anterior.json si actual esta danado. */ }
            if (previa != null) confirmar(new File(dir, "anterior.json"), previa, permitido);
        }
        comprobar(permitido);
        confirmar(actual, datos, permitido);
        return copia;
    }
    private void confirmar(File destino, byte[] datos, BooleanSupplier permitido) throws IOException {
        comprobar(permitido);
        if (escritura == null) escrituraAtomica(destino, datos, permitido);
        else escritura.escribir(destino, datos);
    }
    public synchronized CatalogoFotoPreparacion importar(CatalogoPreparacion p, InputStream origen,
                                                         BooleanSupplier permitido) throws IOException {
        if (origen == null) throw new IOException("Imagen no disponible");
        comprobar(permitido);
        File fotos = new File(directorio(p.getUid(), p.getId()), "fotos");
        crear(fotos);
        File temporal = new File(fotos, UUID.randomUUID() + ".importando");
        try {
            MessageDigest digest = digest();
            long total = 0;
            try (FileOutputStream salida = new FileOutputStream(temporal)) {
                byte[] buffer = new byte[32768];
                int n;
                while ((n = origen.read(buffer)) != -1) {
                    comprobar(permitido);
                    total += n;
                    if (total > MAX_FOTO) throw new IOException("Fotografia demasiado grande");
                    if (espacio.disponible(fotos) < n + 65536L) throw new IOException("Espacio insuficiente");
                    salida.write(buffer, 0, n);
                    digest.update(buffer, 0, n);
                }
                salida.getFD().sync();
            }
            if (total == 0) throw new IOException("Archivo vacio");
            verificador.verificar(temporal);
            comprobar(permitido);
            CatalogoFotoPreparacion foto = new CatalogoFotoPreparacion(hex(digest.digest()));
            File destino = new File(fotos, foto.getArchivo());
            if (!destino.exists()) mover(temporal, destino);
            else if (!foto.getId().equals(hashArchivo(destino))) throw new IOException("Fotografia previa danada");
            return foto;
        } finally {
            // Solo se elimina el temporal de esta operacion, nunca una foto guardada o anterior.
            Files.deleteIfExists(temporal.toPath());
        }
    }
    private static void crear(File dir) throws IOException {
        if (!dir.isDirectory() && !dir.mkdirs()) throw new IOException("No se pudo crear almacenamiento privado");
    }
    private static void comprobar(BooleanSupplier permitido) throws IOException {
        if (Thread.currentThread().isInterrupted() || !permitido.getAsBoolean()) throw new IOException("Operacion interrumpida o sesion cambiada");
    }
    public static void escrituraAtomica(File destino, byte[] datos) throws IOException {
        escrituraAtomica(destino, datos, () -> true);
    }
    private static void escrituraAtomica(File destino, byte[] datos, BooleanSupplier permitido) throws IOException {
        File temporal = new File(destino.getParentFile(), UUID.randomUUID() + ".tmp");
        try {
            try (FileOutputStream salida = new FileOutputStream(temporal)) { salida.write(datos); salida.getFD().sync(); }
            comprobar(permitido);
            mover(temporal, destino);
        } finally { Files.deleteIfExists(temporal.toPath()); }
    }
    private static void mover(File origen, File destino) throws IOException {
        Files.move(origen.toPath(), destino.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static String hash(byte[] datos) { return hex(digest().digest(datos)); }
    private static String hashArchivo(File archivo) throws IOException {
        MessageDigest digest = digest();
        try (InputStream in = new FileInputStream(archivo)) {
            byte[] buffer = new byte[32768]; int n;
            while ((n = in.read(buffer)) != -1) { if (Thread.currentThread().isInterrupted()) throw new IOException("Interrumpido"); digest.update(buffer, 0, n); }
        }
        return hex(digest.digest());
    }
    private static String hex(byte[] datos) {
        StringBuilder s = new StringBuilder();
        for (byte b : datos) s.append(Character.forDigit((b >> 4) & 15, 16)).append(Character.forDigit(b & 15, 16));
        return s.toString();
    }
}
