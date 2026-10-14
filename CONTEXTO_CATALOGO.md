# CONTEXTO_CATALOGO

Generado por lectura del paquete `com.nexbytes.wpfacturaciondemo.catalogo` (rama `fix/duplicados-y-agotados`, working tree sin commitear). Rutas relativas a `app/src/main/java/com/nexbytes/wpfacturaciondemo/`. `ADM` = `admin/`.

## 1. Mapa de clases

Formato: **Clase** — responsabilidad. *Dep:* depende de. *Uso:* la usan.

### Lectura remota y modelos
- **ProductoMaestroCatalogo** — modelo (id, nombre, activo) de `inventario_maestro`. *Uso:* CatalogoDocumentoMapper, CatalogoValidador, CatalogoPublicoRepository, FilaCatalogo, CatalogoFormularioLectura, ADM/CatalogoPublicoFragment.
- **ProductoPublico** — modelo inmutable de `catalogo_publico` (11 campos + id). *Dep:* Timestamp. *Uso:* Mapper, Validador, PublicoRepository, FilaCatalogo, Borrador, FilaPreparacion, PreparacionJson, FormularioLectura, ADM/CatalogoPublicoAdapter, ADM/CatalogoPublicoFragment.
- **FilaCatalogo** — cruce maestro + publico + `verificado`; calcula `Estado` (SIN_PREPARAR / PREPARADO = existe e inactivo / PUBLICADO = activo / NO_VERIFICABLE). *Dep:* ProductoMaestroCatalogo, ProductoPublico. *Uso:* PublicoRepository, Borrador, FormularioLectura, FilaPreparacion, PreparacionJson, ADM/CatalogoPublicoAdapter, ADM/CatalogoPublicoFragment, EditarProductoPublicoActivity.
- **CatalogoValidador** — validacion local de maestro/publico. *Uso:* Mapper, Borrador.
- **CatalogoDocumentoMapper** — `Documento` a modelos; rechaza campos fuera del esquema de 11 y tipos incorrectos; define `DocumentoInvalidoException`. *Dep:* CatalogoFuenteLectura, Validador, modelos. *Uso:* PublicoRepository, FormularioLectura, ADM/CatalogoPublicoFragment, EditarProductoPublicoActivity.
- **CatalogoFuenteLectura** (interface) — contrato inyectable: `Coleccion` (INVENTARIO_MAESTRO, CATALOGO_PUBLICO), `Documento`, `Observador`, `Suscripcion`, `Snapshot`. *Uso:* Mapper, FuenteFirestore, FuenteSimulada, PublicoRepository, FormularioFuenteFirestore, FormularioLectura, ADM/CatalogoLecturaControlador.
- **CatalogoFuenteFirestore** — fuente con `addSnapshotListener` sobre la coleccion completa (sin where/limit/orderBy). *Dep:* FirebaseFirestore (inyectado). *Uso:* ADM/CatalogoPublicoFragment.
- **CatalogoFuenteSimulada** — fuente demo/pruebas. *Uso:* solo tests (`CatalogoLecturaControladorTest`).
- **CatalogoPublicoRepository** — observa ambas colecciones y emite `Resultado` (filas + publicaciones sin maestro + estado de lectura). Solo lectura. *Dep:* FuenteLectura, Mapper, FilaCatalogo. *Uso:* ADM/CatalogoLecturaControlador, ADM/CatalogoPublicoFragment.
- **CatalogoAccesoLectura** — precondiciones locales (sesion ADMIN, proyecto `wpfacturacion-38e46`, uid coincide). *Uso:* ADM/CatalogoPublicoFragment, EditarProductoPublicoActivity.

### Formulario y preparacion local
- **CatalogoFormularioLectura** — lectura puntual de un producto (maestro + publico) y creacion del borrador. *Dep:* Fuente (interface), Mapper, Borrador. *Uso:* EditarProductoPublicoActivity, CatalogoFormularioFuenteFirestore, CatalogoPreparacion, CatalogoPreparacionRepository (`idValido`).
- **CatalogoFormularioFuenteFirestore** — `Fuente` con `get(Source.SERVER)` de `inventario_maestro/{id}` y `catalogo_publico/{id}`. *Uso:* EditarProductoPublicoActivity.
- **CatalogoFormularioBorrador** — estado editable (textos, conectores, destacado) + linea base `original()`. Serializable. *Dep:* FilaCatalogo, ProductoPublico, Validador, CatalogoImagenReferencia. *Uso:* Preparacion, PreparacionJson, FilaPreparacion, PreparacionValidador, Publicador, EditarProductoPublicoActivity.
- **CatalogoImagenReferencia** — valida el texto de `imagen` (ruta relativa o https). *Uso:* Borrador.
- **CatalogoPreparacion** — agregado local: uid + borrador + hasta 3 fotos + principal + token de seleccion. Serializable. *Uso:* EditarProductoPublicoActivity, PreparacionRepository, PreparacionJson, PreparacionValidador, SeleccionFotos, FilaPreparacion, Publicador.
- **CatalogoFotoPreparacion** — idA = SHA-256 del archivo privado. *Uso:* Preparacion, Repository, Json, Validador, SeleccionFotos, Publicador, EditarProductoPublicoActivity.
- **CatalogoSeleccionFotos** — aplica fotos nuevas o sustitucion sobre una copia. *Uso:* EditarProductoPublicoActivity.
- **CatalogoPreparacionRepository** — persistencia en disco privado (JSON atomico + `anterior.json` + fotos inmutables por hash). *Dep:* Codec, Verificador (CatalogoImagenProcesador). *Uso:* EditarProductoPublicoActivity, Publicador.
- **CatalogoPreparacionJson** — `Codec` JSON versionado (version 1). *Uso:* EditarProductoPublicoActivity.
- **CatalogoPreparacionValidador** — `Estado` BORRADOR/PREPARADO. *Uso:* EditarProductoPublicoActivity, Publicador.
- **CatalogoFilaPreparacion** — proyeccion remoto + local (`EstadoLocal`, `hasCambiosLocales`). *Uso:* solo tests (`CatalogoFilaPreparacionTest`).
- **CatalogoImagenProcesador** — miniaturas (480 px), verificacion JPG/PNG y `comprimirWebp` (800 px). *Uso:* EditarProductoPublicoActivity, Publicador, PreparacionRepository (como Verificador).
- **CatalogoTrabajoLocal** — `ExecutorService` de un hilo (`IO`) compartido. *Uso:* EditarProductoPublicoActivity.

### Publicacion
- **CatalogoPublicador** — sube la foto principal y escribe `catalogo_publico/{id}`. *Dep:* Firestore, PreparacionRepository, ImagenProcesador, WorkerClient, Validador. *Uso:* EditarProductoPublicoActivity (`publicarPreparacion`).
- **CatalogoWorkerClient** — cliente HTTP del Worker de Cloudflare. *Dep:* FirebaseAuth. *Uso:* EditarProductoPublicoActivity (solo `HttpException`), CatalogoPublicador.

### Fuera del paquete
- `ADM/AdminHomeActivity` (linea ~78) abre `CatalogoPublicoFragment`.
- `ADM/CatalogoPublicoFragment` usa `CatalogoPublicoRepository`, `CatalogoFuenteFirestore`, `CatalogoAccesoLectura`; navega a `EditarProductoPublicoActivity.crearIntent(...)` (linea ~89).
- `ADM/CatalogoLecturaControlador`, `ADM/CatalogoPublicoAdapter` (+ `CatalogoGaleriaLayout`) usan lectura y filas.
- `ADM/EditarProductoPublicoActivity` usa casi todo el paquete.

## 2. Firmas publicas

Extraidas del codigo (sin cuerpos). Los miembros de interfaces sin `public` explicito (p. ej. `CatalogoFuenteLectura`) se listan como estan declarados. `CatalogoWorkerClient.WORKER_URL` es `private`.

#### `CatalogoAccesoLectura`
```java
public final class CatalogoAccesoLectura
public static final String PROYECTO_ESPERADO = "wpfacturacion-38e46";
public enum Estado
public static Estado validar(boolean sesionActiva, String rol, String uidLocal, String proyecto, String uidFirebase, String uidLectura)
```

#### `CatalogoDocumentoMapper`
```java
public final class CatalogoDocumentoMapper
public static ProductoMaestroCatalogo mapearMaestro(Documento documento) throws DocumentoInvalidoException
public static ProductoPublico mapearPublico(Documento documento) throws DocumentoInvalidoException
public static final class DocumentoInvalidoException extends Exception
public DocumentoInvalidoException(Coleccion coleccion, String id, List<String> errores)
public Coleccion getColeccion()
public String getId()
public List<String> getErrores()
```

#### `CatalogoFilaPreparacion`
```java
public final class CatalogoFilaPreparacion
public enum EstadoLocal
public CatalogoFilaPreparacion(FilaCatalogo filaRemota, CatalogoPreparacion preparacion, Exception errorLocal)
public FilaCatalogo getFilaRemota()
public CatalogoPreparacion getPreparacion()
public Exception getErrorLocal()
public EstadoLocal getEstadoLocal()
public boolean hasCambiosLocales()
public int getNumeroFotos()
public String getFotoPrincipal()
```

#### `CatalogoFormularioBorrador`
```java
public final class CatalogoFormularioBorrador implements Serializable
public static CatalogoFormularioBorrador desde(FilaCatalogo fila)
public CatalogoFormularioBorrador copiar()
public ProductoPublico original()
public String getId()
public boolean isActivo()
public FilaCatalogo.Estado getEstadoEditorial()
public Timestamp getActualizado()
public String getTexto(String campo)
public void editarTexto(String campo, String valor)
public boolean isDestacado()
public void editarDestacado(boolean valor)
public List<String> getConectores()
public void agregarConector(String conector)
public void quitarConector(int indice)
public boolean tieneCambios()
public List<String> validar()
```

#### `CatalogoFormularioFuenteFirestore`
```java
public final class CatalogoFormularioFuenteFirestore implements CatalogoFormularioLectura.Fuente
public CatalogoFormularioFuenteFirestore(FirebaseFirestore cliente)
```

#### `CatalogoFormularioLectura`
```java
public final class CatalogoFormularioLectura
public enum Estado
public interface Fuente
public interface Respuesta
public interface Observador
public static boolean idValido(String id)
public CatalogoFormularioLectura(String id, Fuente fuente)
public void iniciar(Observador nuevo)
public void detener()
```

#### `CatalogoFotoPreparacion`
```java
public final class CatalogoFotoPreparacion implements Serializable
public CatalogoFotoPreparacion(String id)
public String getId()
public String getArchivo()
```

#### `CatalogoFuenteFirestore`
```java
public final class CatalogoFuenteFirestore implements CatalogoFuenteLectura
public CatalogoFuenteFirestore(FirebaseFirestore cliente)
public Suscripcion observar(Coleccion coleccion, Observador observador)
```

#### `CatalogoFuenteLectura`
```java
public interface CatalogoFuenteLectura
enum Coleccion
public String getRuta()
interface Documento
String getId();
Set<String> getCampos();
Object get(String campo);
interface Observador
void onDatos(Snapshot snapshot);
void onError(Exception error);
interface Suscripcion
void cancelar();
final class Snapshot
public Snapshot(List<Documento> documentos, boolean desdeCache, boolean escriturasPendientes, boolean completo)
public List<Documento> getDocumentos()
public boolean isDesdeCache()
public boolean hasEscriturasPendientes()
public boolean isCompleto()
Suscripcion observar(Coleccion coleccion, Observador observador);
```

#### `CatalogoFuenteSimulada`
```java
public final class CatalogoFuenteSimulada implements CatalogoFuenteLectura
public enum Escenario
public CatalogoFuenteSimulada(boolean depuracionHabilitada)
public void emitir(Escenario escenario)
public void reintentar()
public int getListenersActivos()
```

#### `CatalogoImagenProcesador`
```java
public final class CatalogoImagenProcesador implements CatalogoPreparacionRepository.Verificador
public Bitmap miniatura(File foto) throws IOException
public byte[] comprimirWebp(File foto) throws IOException
```

#### `CatalogoImagenReferencia`
```java
public final class CatalogoImagenReferencia
public static boolean esValida(String referencia)
```

#### `CatalogoPreparacion`
```java
public final class CatalogoPreparacion implements Serializable
public CatalogoPreparacion(String uid, CatalogoFormularioBorrador formulario)
public String getUid()
public String getId()
public CatalogoFormularioBorrador getFormulario()
public List<CatalogoFotoPreparacion> getFotos()
public String getPrincipal()
public long getModificado()
public void setModificado(long valor)
public String getSeleccionToken()
public String getSustitucion()
public void iniciarSeleccion(String token, String sustituir)
public void terminarSeleccion()
public boolean contiene(String foto)
public void agregar(CatalogoFotoPreparacion foto)
public void elegirPrincipal(String foto)
public void eliminar(String foto)
public void sustituir(String anterior, CatalogoFotoPreparacion nueva)
public CatalogoPreparacion copiar()
```

#### `CatalogoPreparacionJson`
```java
public final class CatalogoPreparacionJson implements CatalogoPreparacionRepository.Codec
```

#### `CatalogoPreparacionRepository`
```java
public final class CatalogoPreparacionRepository
public interface Codec
public interface Verificador
public interface Escritura
public interface Espacio
public CatalogoPreparacionRepository(File raiz, Codec codec, Verificador verificador)
public CatalogoPreparacionRepository(File raiz, Codec codec, Verificador verificador, Escritura escritura, Espacio espacio)
public File directorio(String uid, String id) throws IOException
public File archivo(CatalogoPreparacion p, CatalogoFotoPreparacion foto) throws IOException
public synchronized CatalogoPreparacion cargar(String uid, String id) throws IOException
public synchronized Set<String> verificarFotos(CatalogoPreparacion p) throws IOException
public static final class Resumen
public Resumen(String id, CatalogoPreparacion preparacion, Exception error)
public String getId()
public CatalogoPreparacion getPreparacion()
public Exception getError()
public synchronized List<Resumen> listarResumenes(String uid) throws IOException
public synchronized CatalogoPreparacion guardar(CatalogoPreparacion p, BooleanSupplier permitido) throws IOException
public synchronized CatalogoFotoPreparacion importar(CatalogoPreparacion p, InputStream origen, BooleanSupplier permitido) throws IOException
public static void escrituraAtomica(File destino, byte[] datos) throws IOException
```

#### `CatalogoPreparacionValidador`
```java
public final class CatalogoPreparacionValidador
public enum Estado
public static Estado estado(CatalogoPreparacion p, Set<String> fotosPrivadasValidas)
```

#### `CatalogoPublicador`
```java
public final class CatalogoPublicador
public interface Progreso
public static final class Resultado
public final String imagenPrincipal;
public final List<String> imagenes;
public CatalogoPublicador(FirebaseFirestore firestore, CatalogoPreparacionRepository repositorio, CatalogoImagenProcesador imagenes)
public Resultado publicar(CatalogoPreparacion p, Map<String, String> subidas, BooleanSupplier permitido, Progreso progreso) throws IOException
```

#### `CatalogoPublicoRepository`
```java
public final class CatalogoPublicoRepository
public enum EstadoLectura
public interface Callback
public CatalogoPublicoRepository(CatalogoFuenteLectura fuente)
public Suscripcion observarCatalogo(Callback callback)
public static final class Lectura<T>
public EstadoLectura getEstado()
public Map<String, T> getDocumentos()
public List<DocumentoInvalidoException> getDocumentosInvalidos()
public Exception getError()
public boolean isDesdeCache()
public boolean hasEscriturasPendientes()
public boolean isCompleta()
public boolean isConfirmada()
public static final class PublicacionSinMaestro
public ProductoPublico getPublicacion()
public boolean isConfirmada()
public static final class Resultado
public Lectura<ProductoMaestroCatalogo> getInventario()
public Lectura<ProductoPublico> getPublicaciones()
public List<FilaCatalogo> getFilas()
public List<PublicacionSinMaestro> getPublicacionesSinMaestro()
public EstadoLectura getEstado()
public void cancelar()
```

#### `CatalogoSeleccionFotos`
```java
public final class CatalogoSeleccionFotos
public static CatalogoPreparacion aplicar(CatalogoPreparacion base, List<CatalogoFotoPreparacion> nuevas)
```

#### `CatalogoTrabajoLocal`
```java
public final class CatalogoTrabajoLocal
public static final ExecutorService IO = Executors.newSingleThreadExecutor(r ->
```

#### `CatalogoValidador`
```java
public final class CatalogoValidador
public static List<String> validarProductoMaestro(ProductoMaestroCatalogo producto)
public static List<String> validarProductoPublico(ProductoPublico producto)
```

#### `CatalogoWorkerClient`
```java
public final class CatalogoWorkerClient
public static final String PUBLIC_BASE_URL = "https://pub-57fccd98f596467aa4642802b7f42e52.r2.dev";
public static final class Subida
public final String key, url;
public static final class HttpException extends IOException
public final int codigo;
public static Subida subirFoto(String idProducto, byte[] webp) throws IOException
public static void borrarFotosPorUrl(List<String> urls) throws IOException
public static String keyDesdeUrl(String url)
```

#### `FilaCatalogo`
```java
public final class FilaCatalogo
public enum Estado
public FilaCatalogo(ProductoMaestroCatalogo maestro, ProductoPublico publico, boolean verificado)
public static FilaCatalogo noVerificable(ProductoMaestroCatalogo maestro)
public ProductoMaestroCatalogo getMaestro()
public ProductoPublico getPublico()
public boolean isVerificado()
public Estado getEstado()
```

#### `ProductoMaestroCatalogo`
```java
public final class ProductoMaestroCatalogo
public ProductoMaestroCatalogo(String id, String nombre, boolean activo)
public String getId()
public String getNombre()
public boolean isActivo()
```

#### `ProductoPublico`
```java
public final class ProductoPublico
public ProductoPublico(String id, String nombre, String busqueda, String categoria, String marca, List<String> conectores, String imagen, String disponibilidad, boolean destacado, boolean activo, double orden, Timestamp actualizado)
public String getId()
public String getNombre()
public String getBusqueda()
public String getCategoria()
public String getMarca()
public List<String> getConectores()
public String getImagen()
public String getDisponibilidad()
public boolean isDestacado()
public boolean isActivo()
public double getOrden()
public Timestamp getActualizado()
```


## 3. Documento `catalogo_publico`

### Campos que escribe hoy `CatalogoPublicador` (11, igual que `catalogoPublicoValido` de las reglas)

| Campo | Tipo Java | Origen |
|---|---|---|
| `nombre` | `String` | `getTexto("nombre").trim()` |
| `busqueda` | `String` | `normalizar(nombre + " " + marca + " " + id)` (NFD sin acentos, minusculas) |
| `categoria` | `String` | `getTexto("categoria")` |
| `marca` | `String` | `getTexto("marca").trim()` |
| `conectores` | `List<String>` | `getConectores()` |
| `imagen` | `String` | URL de la foto principal subida (R2) |
| `disponibilidad` | `String` | `"disponible"` o `"agotado"` |
| `destacado` | `boolean` | `isDestacado()` |
| `activo` | `boolean` | siempre `true` |
| `orden` | `double` | `Double.parseDouble(getTexto("orden").replace(',', '.'))`, 0.0 si no parsea |
| `actualizado` | `FieldValue.serverTimestamp()` | requerido por la regla `== request.time` |

Escritura: `.set(doc, SetOptions.merge())`, id = `p.getId()` (ID de `inventario_maestro` literal).

### Codigo completo

#### CatalogoDocumentoMapper
```java
package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Coleccion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Mapeo explicito de documentos persistidos; no crea valores predeterminados. */
public final class CatalogoDocumentoMapper {
    private static final Set<String> CAMPOS_PUBLICOS = Collections.unmodifiableSet(new LinkedHashSet<>(Arrays.asList(
            "nombre", "busqueda", "categoria", "marca", "conectores", "imagen",
            "disponibilidad", "destacado", "activo", "orden", "actualizado")));

    private CatalogoDocumentoMapper() { }

    public static ProductoMaestroCatalogo mapearMaestro(Documento documento) throws DocumentoInvalidoException {
        Coleccion coleccion = Coleccion.INVENTARIO_MAESTRO;
        Set<String> campos = estructura(documento, coleccion);
        String nombre = obtener(documento, campos, "nombre", String.class, coleccion);
        boolean activo = obtener(documento, campos, "activo", Boolean.class, coleccion);
        ProductoMaestroCatalogo modelo = new ProductoMaestroCatalogo(documento.getId(), nombre, activo);
        validar(documento, coleccion, CatalogoValidador.validarProductoMaestro(modelo));
        return modelo;
    }

    public static ProductoPublico mapearPublico(Documento documento) throws DocumentoInvalidoException {
        Coleccion coleccion = Coleccion.CATALOGO_PUBLICO;
        Set<String> campos = estructura(documento, coleccion);
        if (!CAMPOS_PUBLICOS.containsAll(campos)) {
            throw invalido(documento, coleccion, "estructura: contiene campos ajenos al esquema publico");
        }
        String nombre = obtener(documento, campos, "nombre", String.class, coleccion);
        String busqueda = obtener(documento, campos, "busqueda", String.class, coleccion);
        String categoria = obtener(documento, campos, "categoria", String.class, coleccion);
        String marca = obtener(documento, campos, "marca", String.class, coleccion);
        List<?> lista = obtener(documento, campos, "conectores", List.class, coleccion);
        List<String> conectores = new ArrayList<>();
        for (int i = 0; i < lista.size(); i++) {
            if (!(lista.get(i) instanceof String)) {
                throw invalido(documento, coleccion, "conectores[" + i + "]: debe ser string");
            }
            conectores.add((String) lista.get(i));
        }
        String imagen = obtener(documento, campos, "imagen", String.class, coleccion);
        String disponibilidad = obtener(documento, campos, "disponibilidad", String.class, coleccion);
        boolean destacado = obtener(documento, campos, "destacado", Boolean.class, coleccion);
        boolean activo = obtener(documento, campos, "activo", Boolean.class, coleccion);
        Number numero = obtener(documento, campos, "orden", Number.class, coleccion);
        Timestamp actualizado = obtener(documento, campos, "actualizado", Timestamp.class, coleccion);
        ProductoPublico modelo = new ProductoPublico(documento.getId(), nombre, busqueda, categoria, marca,
                conectores, imagen, disponibilidad, destacado, activo, numero.doubleValue(), actualizado);
        validar(documento, coleccion, CatalogoValidador.validarProductoPublico(modelo));
        return modelo;
    }

    private static Set<String> estructura(Documento documento, Coleccion coleccion) throws DocumentoInvalidoException {
        if (documento == null || documento.getId() == null || documento.getId().isEmpty()) {
            throw invalido(documento, coleccion, "id: documento sin identidad valida");
        }
        Set<String> campos = documento.getCampos();
        if (campos == null) throw invalido(documento, coleccion, "estructura: campos no disponibles");
        return campos;
    }

    private static <T> T obtener(Documento documento, Set<String> campos, String campo,
                                 Class<T> tipo, Coleccion coleccion) throws DocumentoInvalidoException {
        if (!campos.contains(campo)) throw invalido(documento, coleccion, campo + ": campo ausente");
        Object valor = documento.get(campo);
        if (!tipo.isInstance(valor)) throw invalido(documento, coleccion, campo + ": tipo incompatible o null");
        return tipo.cast(valor);
    }

    private static void validar(Documento documento, Coleccion coleccion, List<String> errores)
            throws DocumentoInvalidoException {
        if (!errores.isEmpty()) throw new DocumentoInvalidoException(coleccion, documento.getId(), errores);
    }

    private static DocumentoInvalidoException invalido(Documento documento, Coleccion coleccion, String error) {
        return new DocumentoInvalidoException(coleccion, documento == null ? null : documento.getId(),
                Collections.singletonList(error));
    }

    public static final class DocumentoInvalidoException extends Exception {
        private final Coleccion coleccion;
        private final String id;
        private final List<String> errores;

        public DocumentoInvalidoException(Coleccion coleccion, String id, List<String> errores) {
            super(coleccion.getRuta() + "/" + id + ": " + String.join("; ", errores));
            this.coleccion = coleccion;
            this.id = id;
            this.errores = Collections.unmodifiableList(new ArrayList<>(errores));
        }

        public Coleccion getColeccion() { return coleccion; }
        public String getId() { return id; }
        public List<String> getErrores() { return errores; }
    }
}
```

#### CatalogoPublicoRepository
```java
package com.nexbytes.wpfacturaciondemo.catalogo;

import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoDocumentoMapper.DocumentoInvalidoException;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Coleccion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Documento;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Observador;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Snapshot;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteLectura.Suscripcion;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Repositorio solo de lectura; el constructor no inicia consultas ni listeners. */
public final class CatalogoPublicoRepository {
    public enum EstadoLectura {
        CARGANDO, CONFIRMADO_SERVIDOR, CACHE, NO_CONFIRMADO, ERROR_CONSULTA, DOCUMENTO_INVALIDO
    }

    public interface Callback {
        /** Incluye carga, datos, origen, errores y publicaciones sin maestro. */
        void onCambio(Resultado resultado);
    }

    private final CatalogoFuenteLectura fuente;

    public CatalogoPublicoRepository(CatalogoFuenteLectura fuente) {
        this.fuente = Objects.requireNonNull(fuente);
    }

    /** Inicia dos lecturas completas. El llamador debe cancelar al dejar de observar. */
    public Suscripcion observarCatalogo(Callback callback) {
        Observacion observacion = new Observacion(Objects.requireNonNull(callback));
        observacion.emitir();
        observacion.registrar(Coleccion.INVENTARIO_MAESTRO);
        observacion.registrar(Coleccion.CATALOGO_PUBLICO);
        return observacion;
    }

    public static final class Lectura<T> {
        private final EstadoLectura estado;
        private final Map<String, T> documentos;
        private final List<DocumentoInvalidoException> documentosInvalidos;
        private final Exception error;
        private final boolean desdeCache, escriturasPendientes, completa;

        private Lectura(EstadoLectura estado, Map<String, T> documentos,
                        List<DocumentoInvalidoException> invalidos, Exception error,
                        boolean desdeCache, boolean escriturasPendientes, boolean completa) {
            this.estado = estado;
            this.documentos = Collections.unmodifiableMap(new LinkedHashMap<>(documentos));
            this.documentosInvalidos = Collections.unmodifiableList(new ArrayList<>(invalidos));
            this.error = error;
            this.desdeCache = desdeCache;
            this.escriturasPendientes = escriturasPendientes;
            this.completa = completa;
        }

        public EstadoLectura getEstado() { return estado; }
        public Map<String, T> getDocumentos() { return documentos; }
        public List<DocumentoInvalidoException> getDocumentosInvalidos() { return documentosInvalidos; }
        public Exception getError() { return error; }
        public boolean isDesdeCache() { return desdeCache; }
        public boolean hasEscriturasPendientes() { return escriturasPendientes; }
        public boolean isCompleta() { return completa; }
        public boolean isConfirmada() { return estado == EstadoLectura.CONFIRMADO_SERVIDOR; }
    }

    /** Es una candidata mientras el cruce no este confirmado; nunca inventa un maestro. */
    public static final class PublicacionSinMaestro {
        private final ProductoPublico publicacion;
        private final boolean confirmada;
        private PublicacionSinMaestro(ProductoPublico publicacion, boolean confirmada) {
            this.publicacion = publicacion;
            this.confirmada = confirmada;
        }
        public ProductoPublico getPublicacion() { return publicacion; }
        public boolean isConfirmada() { return confirmada; }
    }

    public static final class Resultado {
        private final Lectura<ProductoMaestroCatalogo> inventario;
        private final Lectura<ProductoPublico> publicaciones;
        private final List<FilaCatalogo> filas;
        private final List<PublicacionSinMaestro> publicacionesSinMaestro;

        private Resultado(Lectura<ProductoMaestroCatalogo> inventario, Lectura<ProductoPublico> publicaciones) {
            this.inventario = inventario;
            this.publicaciones = publicaciones;
            boolean verificado = inventario.isConfirmada() && publicaciones.isConfirmada();
            List<FilaCatalogo> cruce = new ArrayList<>();
            for (ProductoMaestroCatalogo maestro : inventario.getDocumentos().values()) {
                cruce.add(new FilaCatalogo(maestro, publicaciones.getDocumentos().get(maestro.getId()), verificado));
            }
            List<PublicacionSinMaestro> sinMaestro = new ArrayList<>();
            for (ProductoPublico publico : publicaciones.getDocumentos().values()) {
                if (!inventario.getDocumentos().containsKey(publico.getId())) {
                    sinMaestro.add(new PublicacionSinMaestro(publico, verificado));
                }
            }
            filas = Collections.unmodifiableList(cruce);
            publicacionesSinMaestro = Collections.unmodifiableList(sinMaestro);
        }

        public Lectura<ProductoMaestroCatalogo> getInventario() { return inventario; }
        public Lectura<ProductoPublico> getPublicaciones() { return publicaciones; }
        public List<FilaCatalogo> getFilas() { return filas; }
        public List<PublicacionSinMaestro> getPublicacionesSinMaestro() { return publicacionesSinMaestro; }

        public EstadoLectura getEstado() {
            EstadoLectura[] prioridad = { EstadoLectura.ERROR_CONSULTA, EstadoLectura.DOCUMENTO_INVALIDO,
                    EstadoLectura.CARGANDO, EstadoLectura.CACHE, EstadoLectura.NO_CONFIRMADO };
            for (EstadoLectura estado : prioridad) {
                if (inventario.getEstado() == estado || publicaciones.getEstado() == estado) return estado;
            }
            return EstadoLectura.CONFIRMADO_SERVIDOR;
        }
    }

    private interface Mapeador<T> {
        T mapear(Documento documento) throws DocumentoInvalidoException;
    }

    private static <T> Lectura<T> convertir(Snapshot snapshot, Coleccion coleccion, Mapeador<T> mapeador) {
        Map<String, T> modelos = new LinkedHashMap<>();
        Set<String> idsVistos = new HashSet<>();
        List<DocumentoInvalidoException> invalidos = new ArrayList<>();
        for (Documento documento : snapshot.getDocumentos()) {
            try {
                T modelo = mapeador.mapear(documento);
                String id = documento.getId();
                if (!idsVistos.add(id)) {
                    modelos.remove(id);
                    throw new DocumentoInvalidoException(coleccion, id,
                            Collections.singletonList("id: duplicado en la lectura"));
                }
                modelos.put(id, modelo);
            } catch (DocumentoInvalidoException e) {
                invalidos.add(e);
            }
        }
        EstadoLectura estado = !invalidos.isEmpty() ? EstadoLectura.DOCUMENTO_INVALIDO
                : snapshot.isDesdeCache() ? EstadoLectura.CACHE
                : snapshot.hasEscriturasPendientes() || !snapshot.isCompleto() ? EstadoLectura.NO_CONFIRMADO
                : EstadoLectura.CONFIRMADO_SERVIDOR;
        return new Lectura<>(estado, modelos, invalidos, null, snapshot.isDesdeCache(),
                snapshot.hasEscriturasPendientes(), snapshot.isCompleto());
    }

    private static <T> Lectura<T> cargando() {
        return new Lectura<>(EstadoLectura.CARGANDO, Collections.emptyMap(), Collections.emptyList(),
                null, false, false, false);
    }

    private static <T> Lectura<T> conError(Lectura<T> previa, Exception error) {
        return new Lectura<>(EstadoLectura.ERROR_CONSULTA, previa.documentos, previa.documentosInvalidos,
                error, previa.desdeCache, previa.escriturasPendientes, previa.completa);
    }

    private final class Observacion implements Suscripcion {
        private Callback callback;
        private boolean cancelada;
        private final List<Suscripcion> registros = new ArrayList<>();
        private Lectura<ProductoMaestroCatalogo> inventario = cargando();
        private Lectura<ProductoPublico> publicaciones = cargando();

        Observacion(Callback callback) { this.callback = callback; }

        void registrar(Coleccion coleccion) {
            synchronized (this) { if (cancelada) return; }
            Suscripcion registro;
            try {
                registro = Objects.requireNonNull(fuente.observar(coleccion, new Observador() {
                    @Override public void onDatos(Snapshot snapshot) { recibir(coleccion, snapshot); }
                    @Override public void onError(Exception error) { fallar(coleccion, error); }
                }), "La fuente debe devolver una suscripcion");
            } catch (RuntimeException e) {
                fallar(coleccion, e);
                return;
            }
            boolean retirar;
            synchronized (this) {
                retirar = cancelada;
                if (!retirar) registros.add(registro);
            }
            if (retirar) registro.cancelar();
        }

        synchronized void recibir(Coleccion coleccion, Snapshot snapshot) {
            if (cancelada) return;
            if (snapshot == null) {
                fallar(coleccion, new IllegalStateException("La fuente entrego un snapshot null"));
                return;
            }
            try {
                if (coleccion == Coleccion.INVENTARIO_MAESTRO) {
                    inventario = convertir(snapshot, coleccion, CatalogoDocumentoMapper::mapearMaestro);
                } else {
                    publicaciones = convertir(snapshot, coleccion, CatalogoDocumentoMapper::mapearPublico);
                }
            } catch (RuntimeException e) {
                fallar(coleccion, e);
                return;
            }
            emitir();
        }

        synchronized void fallar(Coleccion coleccion, Exception error) {
            if (cancelada) return;
            Exception causa = error != null ? error : new IllegalStateException("Error de consulta sin causa");
            if (coleccion == Coleccion.INVENTARIO_MAESTRO) inventario = conError(inventario, causa);
            else publicaciones = conError(publicaciones, causa);
            emitir();
        }

        synchronized void emitir() {
            if (!cancelada) callback.onCambio(new Resultado(inventario, publicaciones));
        }

        @Override
        public void cancelar() {
            List<Suscripcion> retirar;
            synchronized (this) {
                if (cancelada) return;
                cancelada = true;
                callback = null;
                retirar = new ArrayList<>(registros);
                registros.clear();
            }
            RuntimeException fallo = null;
            for (Suscripcion registro : retirar) {
                try { registro.cancelar(); }
                catch (RuntimeException e) {
                    if (fallo == null) fallo = e;
                    else fallo.addSuppressed(e);
                }
            }
            if (fallo != null) throw fallo;
        }
    }
}
```

#### ProductoPublico
```java
package com.nexbytes.wpfacturaciondemo.catalogo;

import com.google.firebase.Timestamp;
import com.google.firebase.firestore.Exclude;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Datos publicos locales; no realiza lecturas, escrituras ni genera timestamps. */
public final class ProductoPublico {
    private final String id;
    private final String nombre;
    private final String busqueda;
    private final String categoria;
    private final String marca;
    private final List<String> conectores;
    private final String imagen;
    private final String disponibilidad;
    private final boolean destacado;
    private final boolean activo;
    private final double orden;
    private final Timestamp actualizado;

    public ProductoPublico(String id, String nombre, String busqueda, String categoria,
                           String marca, List<String> conectores, String imagen,
                           String disponibilidad, boolean destacado, boolean activo,
                           double orden, Timestamp actualizado) {
        this.id = id;
        this.nombre = nombre;
        this.busqueda = busqueda;
        this.categoria = categoria;
        this.marca = marca;
        this.conectores = conectores == null ? null
                : Collections.unmodifiableList(new ArrayList<>(conectores));
        this.imagen = imagen;
        this.disponibilidad = disponibilidad;
        this.destacado = destacado;
        this.activo = activo;
        this.orden = orden;
        this.actualizado = actualizado;
    }

    /** Metadato local; se excluye de una eventual serializacion de propiedades. */
    @Exclude
    public String getId() { return id; }
    public String getNombre() { return nombre; }
    public String getBusqueda() { return busqueda; }
    public String getCategoria() { return categoria; }
    public String getMarca() { return marca; }
    public List<String> getConectores() { return conectores; }
    public String getImagen() { return imagen; }
    public String getDisponibilidad() { return disponibilidad; }
    public boolean isDestacado() { return destacado; }
    public boolean isActivo() { return activo; }
    public double getOrden() { return orden; }
    public Timestamp getActualizado() { return actualizado; }
}
```

#### CatalogoPublicador
```java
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
```


## 4. Escrituras a Firestore dentro del paquete `catalogo`

Busqueda de `set/update/delete/add/batch/runTransaction/commit` sobre Firestore:

| Archivo:linea | Operacion | Coleccion / documento |
|---|---|---|
| `catalogo/CatalogoPublicador.java:86-87` | `set(doc, SetOptions.merge())` dentro de `Tasks.await(..., 20 s)` | `catalogo_publico/{p.getId()}` |

Es la **unica** escritura. No hay `update`, `delete`, `add`, `batch` ni transacciones.

**`inventario_maestro` no se escribe.** Solo se lee:
- `catalogo/CatalogoFormularioFuenteFirestore.java:27` — `get(Source.SERVER)` de `inventario_maestro/{id}`.
- `catalogo/CatalogoFuenteFirestore.java:29` — `addSnapshotListener` sobre la coleccion indicada por `Coleccion.getRuta()` (`inventario_maestro` y `catalogo_publico`).
- `catalogo/CatalogoFormularioFuenteFirestore.java:28` — `get(Source.SERVER)` de `catalogo_publico/{id}`.

Las reglas de produccion exigen ademas que `inventario_maestro/{id}` exista para crear una publicacion.

## 5. Flujos

### 5.1 Seleccion de fotos (local, `EditarProductoPublicoActivity`)
1. `abrirAgregarFotos()` llama a `abrirSelector(multiple, sustituir)` (linea ~492).
2. `ejecutarGuardado` hace un checkpoint en disco con un `seleccionToken` antes de abrir otra Activity.
3. Photo Picker de `androidx.activity` (`PickVisualMedia` ImageOnly; `PickMultipleVisualMedia(2|3)` segun cupo).
4. `recibirSeleccion` llama a `procesarResultadoPendiente()` (linea ~513): importa cada URI `content://` con `repositorio.importar(...)` a `<noBackupFilesDir>/catalogo_preparaciones/v1/...`, calcula SHA-256 y `CatalogoImagenProcesador.verificar` (solo acepta JPG y PNG; otro MIME lanza `IOException`). Luego `CatalogoSeleccionFotos.aplicar` y `repositorio.guardar`.
5. Fallos: cualquier excepcion llega a `errorLocal` (mensaje de "sin espacio", "maximo" o error local generico). Si el usuario cancela el selector, se limpia el token. Un token distinto al guardado en disco aborta ("Seleccion anterior"). No se persisten URIs: una importacion cortada requiere volver a elegir.

### 5.2 Publicar (`EditarProductoPublicoActivity.publicarPreparacion`, linea ~394, y `CatalogoPublicador.publicar`)
Precondiciones en UI: `verificarAcceso()` (sesion ADMIN, proyecto, uid), no `ocupado`, `preparacion != null` y estado local `PREPARADO` (nombre y categoria con texto, disponibilidad valida, 1-3 fotos validas con principal). Si no se cumple: mensaje `catalogo_publicar_incompleta` y no hace nada.

Despues, en `CatalogoTrabajoLocal.IO`:
1. `repositorio.guardar(copia)` persiste la preparacion actual. *Falla:* error en pantalla, boton "Reintentar publicacion".
2. `publicador.publicar(...)`:
    1. `verificarFotos` y nuevo chequeo de estado `PREPARADO`. *Falla:* `IOException`.
    2. Si `subidas` (mapa en memoria `idFoto -> URL`, campo de la Activity) no tiene la principal: `comprimirWebp(archivo privado)` (max 800 px, calidad 85, 70, 55, 40 hasta <=100 KB; error si queda >300 KB; `WEBP_LOSSY` en API>=30, `WEBP` antes). *Falla:* `IOException`; nada se ha subido.
    3. `CatalogoWorkerClient.subirFoto(id, webp)`: `POST /upload?id=<id>`. Un 401 refresca el token y reintenta una vez. La URL devuelta debe empezar por `PUBLIC_BASE_URL`, si no `IOException`. Se guarda en `subidas`. *Falla:* mensaje segun codigo (401/403 sin autorizacion, 413/415 foto invalida) u otro.
    4. `set(doc, merge)` en `catalogo_publico/{id}` (timeout 20 s). *Falla:* `IOException("No se pudo guardar en el catalogo")`; la foto ya subida queda en R2 y en `subidas`, de modo que Reintentar no la vuelve a subir; si el usuario sale, nadie la borra (queda huerfana).
    5. Limpieza: si el `imagen` anterior del borrador es una URL de nuestro R2 y no es la nueva, `POST /delete` con su key. *Falla:* se ignora (queda huerfana).
3. Se actualiza `imagen` en la copia local y `repositorio.guardar` otra vez. *Falla:* la UI muestra error aunque Firestore ya se escribio; reintentar es idempotente (`merge`, foto cacheada).
4. Exito: `subidas.clear()`, `setResult(RESULT_OK)`, snackbar `catalogo_publicar_ok`. Cualquier error: `ocupacion(false)`, boton `catalogo_publicar_reintentar` y mensaje `catalogo_publicar_error`.

Solo se publica la **foto principal** (las reglas aceptan un unico `imagen`). Las otras quedan solo en el dispositivo. `subidas` vive en memoria: si se destruye la Activity se pierde la cache.

### 5.3 Despublicar
**No implementado.** No existe metodo ni boton. Las reglas lo permiten con `activo=false` (update) y prohiben `delete`.

### 5.4 Borrado de fotos
Unico camino: la limpieza de la portada anterior dentro de `publicar` (paso 2.5). No existe `descartarSubidas` ni borrado al despublicar.

## 6. Worker (Cloudflare)

- Base: `https://enertek-catalogo-api.facturawp2026.workers.dev` (`private static final WORKER_URL`).
- Base publica de imagenes: `https://pub-57fccd98f596467aa4642802b7f42e52.r2.dev` (`PUBLIC_BASE_URL`).
- Endpoints (ambos `POST`):
    - `/upload?id=<id URL-encoded>`, `Content-Type: image/webp`, cuerpo = bytes; respuesta JSON con `key` y `url`.
    - `/delete`, `Content-Type: application/json`, cuerpo `{"keys": ["..."]}`.
- Token: `FirebaseAuth.getInstance().getCurrentUser().getIdToken(forzar)` bloqueante con `Tasks.await(..., 15 s)`; se envia como `Authorization: Bearer <token>`. Ante HTTP 401 se pide con `forzar=true` y se repite una vez.
- Transporte: `HttpURLConnection`, connect 15 s, read 30 s, `setFixedLengthStreamingMode`.
- Key: **la app no la arma**; la devuelve el Worker en `/upload` (`json.getString("key")`). Para borrar, `keyDesdeUrl(url)` es la `url` sin el prefijo `PUBLIC_BASE_URL + "/"`; devuelve `null` si la URL no es de ese origen (entonces no se borra). El formato exacto de la key lo decide el Worker, cuyo codigo no esta en este repo; tambien es el Worker quien debe restringir `/upload` y `/delete` a ADMIN.

## 7. Estado local de preparacion

- **No usa SharedPreferences.** Archivos en `getNoBackupFilesDir()/catalogo_preparaciones/v1/<sha256(uid)>/<sha256(id)>/`:
    - `preparacion.json` (actual) y `anterior.json` (copia previa valida), escritura atomica con temporal + `ATOMIC_MOVE`.
    - `fotos/<sha256>.foto`, inmutables por contenido.
- JSON version 1 (`CatalogoPreparacionJson`): `uid`, `id`, `original` (linea base remota), `remoto` (`FilaCatalogo.Estado`), `textos` (nombre, busqueda, categoria, marca, imagen, disponibilidad, orden), `conectores`, `destacado`, `fotos[]`, `principal`, `modificado`, `seleccion`, `sustitucion`.
- La `CatalogoPreparacion` tambien viaja serializada en el `Bundle` de `onSaveInstanceState` (sin fotos) para recreacion.
- Estados:
    - `CatalogoPreparacionValidador.Estado`: `BORRADOR`, `PREPARADO` (el que muestra la pantalla y condiciona Publicar).
    - `FilaCatalogo.Estado` (remoto): `SIN_PREPARAR`, `PREPARADO` (existe e inactivo), `PUBLICADO` (activo), `NO_VERIFICABLE`.
    - `CatalogoFilaPreparacion.EstadoLocal`: `SIN_GUARDAR`, `BORRADOR`, `LISTO`, `ERROR_LOCAL` (solo en tests).
- "Cambios sin publicar": **no existe una comprobacion real contra lo publicado en la pantalla.** Lo que hay:
    - `EditarProductoPublicoActivity.sucio`: pasa a `true` al editar campo, switch o foto (`cambio()`) y a `false` al guardar; controla el texto "cambios sin guardar" y el dialogo de salida. Es "sin guardar en disco", no "sin publicar".
    - `CatalogoFormularioBorrador.tieneCambios()`: compara textos, conectores y destacado con la linea base `original()`; nadie lo llama en `main`. Tras publicar, `original()` no se actualiza, asi que seguiria en `true`.
    - `CatalogoFilaPreparacion.hasCambiosLocales()`: compara nombre, categoria, marca, disponibilidad y destacado con el publico remoto (ignora fotos, como dice su propio comentario); solo se usa en tests.

## 8. Pantallas

- `ADM/AdminHomeActivity` (menu `nav_catalogo_web`) abre **`CatalogoPublicoFragment`**: layout `fragment_catalogo_publico.xml`; filas con `item_producto_catalogo_publico.xml` (`CatalogoPublicoAdapter`, `CatalogoGaleriaLayout`, `CatalogoLecturaControlador`). Lista el catalogo con filtros TODOS / SIN_PREPARAR / PREPARADOS / PUBLICADOS.
- **`EditarProductoPublicoActivity`** ("Preparar producto para Catalogo web"): `activity_editar_producto_publico.xml`, `item_catalogo_foto_preparacion.xml`, `item_catalogo_agregar_foto.xml`, `menu/menu_catalogo_foto.xml`, drawables `bg_catalogo_*` e `ic_catalogo_*`. Botones `catalogo_preparacion_guardar` y `catalogo_preparacion_publicar`. Registrada en `AndroidManifest.xml` (`.admin.EditarProductoPublicoActivity`, `adjustResize`, tema NoActionBar).
- Textos: `res/values/strings.xml`, `catalogo_ux.xml`, `catalogo_publicar.xml`.

## 9. Build

De `app/build.gradle`: `compileSdk 37`, `minSdk 26`, `targetSdk 35`, Java 11, `buildConfig true`; AGP 9.3.3 (`gradle/libs.versions.toml`).
- Firebase: `platform('com.google.firebase:firebase-bom:33.7.0')` (hardcodeado; el catalogo declara `firebaseBom = 34.18.0` pero `build.gradle` no lo usa), `firebase-firestore`, `firebase-auth`, plugin `google-services` 4.5.0.
- Photo Picker: `libs.activity.ktx` = `androidx.activity:activity-ktx:1.13.0` (`ActivityResultContracts.PickVisualMedia`).
- `appcompat` 1.8.0, `material` 1.14.0, `constraintlayout` 2.2.2, `viewpager2` 1.1.0, `swiperefreshlayout` 1.1.0.
- Tests: `junit` 4.13.2, `androidx.test.ext:junit` 1.3.0, `espresso-core` 3.7.0.
- Sin OkHttp ni Retrofit (se usa `HttpURLConnection`). Discrepancia: `CLAUDE.md` dice minSdk 31; `app/build.gradle` dice 26.

## 10. Pendientes / TODO

- No hay `TODO` ni `FIXME` literales en el paquete (busqueda en `catalogo/` y en las clases `admin/` de catalogo).
- Observaciones encontradas en el codigo:
    - `CatalogoFilaPreparacion` (comentario en el constructor): no se compara la foto con lo publicado; solo campos textuales y booleanos.
    - Despublicar no esta implementado; no hay limpieza de fotos huerfanas al salir sin publicar.
    - Solo se publica la foto principal (las reglas de Firestore aceptan solo `imagen`); la pantalla permite 3 fotos y no avisa.
    - `CatalogoImagenProcesador.verificar` solo acepta JPG/PNG; otros formatos del selector (HEIC, WebP) fallan al importar.
    - `CatalogoFilaPreparacion` y `CatalogoFuenteSimulada` solo se usan en tests.
    - `CatalogoFormularioBorrador.tieneCambios()` no se usa y la linea base `original()` no se actualiza tras publicar.
    - `CatalogoWorkerClient`, `CatalogoPublicador` y `publicarPreparacion` no tienen tests.
    - `CLAUDE.md` describe `imagenes[]` y `disponible`, que no coinciden con el esquema real (`imagen`, `disponibilidad`).
