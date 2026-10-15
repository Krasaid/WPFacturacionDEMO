package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.View;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.chip.ChipGroup;
import com.google.android.material.textfield.TextInputEditText;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.admin.CatalogoPublicoAdapter.FiltradoLocal;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoAccesoLectura;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoAccesoLectura.Estado;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoDocumentoMapper.DocumentoInvalidoException;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFuenteFirestore;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoFilaPreparacion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoImagenProcesador;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPreparacion;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPreparacionJson;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPreparacionRepository;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicador;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.EstadoLectura;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.Lectura;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoPublicoRepository.Resultado;
import com.nexbytes.wpfacturaciondemo.catalogo.CatalogoTrabajoLocal;
import com.nexbytes.wpfacturaciondemo.catalogo.FilaCatalogo;
import com.nexbytes.wpfacturaciondemo.catalogo.ProductoMaestroCatalogo;
import com.nexbytes.wpfacturaciondemo.catalogo.ProductoPublico;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Catalogo ADMIN de solo lectura con el cliente Firebase principal existente. */
public class CatalogoPublicoFragment extends Fragment {
    // Se conservan las claves anteriores para restaurar busqueda y filtro.
    private static final String ESTADO_BUSQUEDA = "catalogo_web_busqueda_demo";
    private static final String ESTADO_FILTRO = "catalogo_web_filtro_demo";
    private String textoBusqueda = "";
    private FiltradoLocal.Filtro filtro = FiltradoLocal.Filtro.TODOS;
    private CatalogoLecturaControlador controlador;
    private FirebaseApp appPrincipal;
    private FirebaseAuth authPrincipal, authObservada;
    private FirebaseAuth.AuthStateListener listenerAuth;
    private String uidLectura, uidAutorizado;
    private long generacionAuth;
    private boolean pantallaActiva;
    private CatalogoPublicoAdapter adapter;
    // Preparaciones locales por ID; se recargan al abrir y al volver del editor, no en cada snapshot.
    private Map<String, CatalogoPreparacion> preparacionesLocales = Collections.emptyMap();
    private CatalogoLecturaControlador.Vista ultimaVista;
    private long generacionLocales;
    private RecyclerView recycler;
    private TextInputEditText editBuscar;
    private ChipGroup filtros;
    private TextWatcher observadorBusqueda;
    private View controles, progreso, reintentar;
    private TextView contador, mensaje, incidencias;

    public CatalogoPublicoFragment() { super(R.layout.fragment_catalogo_publico); }

    @Override public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        if (savedInstanceState != null) {
            textoBusqueda = savedInstanceState.getString(ESTADO_BUSQUEDA, "");
            try {
                filtro = FiltradoLocal.Filtro.valueOf(savedInstanceState.getString(ESTADO_FILTRO, "TODOS"));
            } catch (IllegalArgumentException | NullPointerException e) {
                filtro = FiltradoLocal.Filtro.TODOS;
            }
        }
    }

    @Override public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        controles = view.findViewById(R.id.catalogo_web_controles);
        contador = view.findViewById(R.id.catalogo_web_contador);
        mensaje = view.findViewById(R.id.catalogo_web_mensaje);
        incidencias = view.findViewById(R.id.catalogo_web_incidencias);
        progreso = view.findViewById(R.id.catalogo_web_cargando);
        reintentar = view.findViewById(R.id.catalogo_web_reintentar);
        recycler = view.findViewById(R.id.recycler_catalogo_publico);
        recycler.setLayoutManager(new LinearLayoutManager(requireContext()));
        adapter = new CatalogoPublicoAdapter(idOriginal -> {
            if (comprobarAcceso()) lanzadorEdicion.launch(EditarProductoPublicoActivity.crearIntent(requireContext(), idOriginal));
        });
        adapter.setOnDespublicar(this::confirmarDespublicar);
        recycler.setAdapter(adapter);
        editBuscar = view.findViewById(R.id.catalogo_web_busqueda);
        filtros = view.findViewById(R.id.catalogo_web_filtros);
        editBuscar.setText(textoBusqueda);
        filtros.check(idDelFiltro());
        observadorBusqueda = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                textoBusqueda = s.toString();
                aplicarFiltro();
            }
        };
        editBuscar.addTextChangedListener(observadorBusqueda);
        filtros.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            int id = checkedIds.get(0);
            filtro = id == R.id.catalogo_web_filtro_sin_preparar ? FiltradoLocal.Filtro.SIN_PREPARAR
                    : id == R.id.catalogo_web_filtro_publicados ? FiltradoLocal.Filtro.PUBLICADOS
                    : FiltradoLocal.Filtro.TODOS;
            aplicarFiltro();
        });
        reintentar.setOnClickListener(v -> iniciarLectura(true));
        // Hasta onStart no se accede a Firebase ni se registra ninguna lectura.
    }

    private final androidx.activity.result.ActivityResultLauncher<android.content.Intent> lanzadorEdicion =
            registerForActivityResult(new androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult(), resultado -> {
                if (resultado.getResultCode() != android.app.Activity.RESULT_OK || getView() == null) return;
                String accion = resultado.getData() == null ? null : resultado.getData().getStringExtra("accion");
                int texto = "publicado".equals(accion) ? R.string.catalogo_publicar_ok
                        : "despublicado".equals(accion) ? R.string.catalogo_web_despublicado_ok
                        : R.string.catalogo_web_guardado_exito;
                com.google.android.material.snackbar.Snackbar.make(getView(), texto,
                        com.google.android.material.snackbar.Snackbar.LENGTH_LONG).show();
            });

    private void confirmarDespublicar(String id, String nombre) {
        if (!comprobarAcceso()) return;
        new com.google.android.material.dialog.MaterialAlertDialogBuilder(requireContext())
                .setTitle(R.string.catalogo_web_despublicar)
                .setMessage(getString(R.string.catalogo_web_despublicar_confirmar, nombre))
                .setPositiveButton(R.string.catalogo_web_despublicar, (d, w) -> despublicar(id))
                .setNegativeButton(R.string.cancelar, null).show();
    }

    /** Pone activo=false (despublicar); la lista se refresca sola con el listener de lectura. */
    private void despublicar(String id) {
        if (!comprobarAcceso()) return;
        FirebaseFirestore cliente = FirebaseFirestore.getInstance(appPrincipal);
        String uid = uidAutorizado;
        CatalogoTrabajoLocal.IO.execute(() -> {
            Exception error = null;
            try { new CatalogoPublicador(cliente).despublicar(id); } catch (Exception e) { error = e; }
            Exception fallo = error;
            android.app.Activity actividad = getActivity();
            if (actividad == null) return;
            actividad.runOnUiThread(() -> {
                if (!isAdded() || getView() == null || !pantallaActiva || uid == null || !uid.equals(uidAutorizado)) return;
                String texto = fallo == null ? getString(R.string.catalogo_web_despublicado_ok)
                        : getString(R.string.catalogo_web_despublicar_error,
                        fallo.getMessage() == null ? "" : fallo.getMessage());
                com.google.android.material.snackbar.Snackbar.make(getView(), texto,
                        com.google.android.material.snackbar.Snackbar.LENGTH_LONG).show();
            });
        });
    }

    @Override public void onStart() {
        super.onStart();
        pantallaActiva = true;
        iniciarLectura(false);
        observarAutenticacion();
        cargarPreparacionesLocales();
    }

    /** Lee las preparaciones privadas del disco (una vez por apertura o regreso del editor). */
    private void cargarPreparacionesLocales() {
        if (!comprobarAcceso() || getContext() == null) return;
        String uid = uidAutorizado;
        long turno = ++generacionLocales;
        java.io.File raiz = new java.io.File(requireContext().getNoBackupFilesDir(), "catalogo_preparaciones/v1");
        CatalogoTrabajoLocal.IO.execute(() -> {
            Map<String, CatalogoPreparacion> locales = new HashMap<>();
            try {
                CatalogoPreparacionRepository repositorio = new CatalogoPreparacionRepository(raiz,
                        new CatalogoPreparacionJson(), new CatalogoImagenProcesador());
                for (CatalogoPreparacionRepository.Resumen resumen : repositorio.listarResumenes(uid)) {
                    if (resumen.getPreparacion() != null) locales.put(resumen.getId(), resumen.getPreparacion());
                }
            } catch (java.io.IOException | RuntimeException e) {
                locales.clear(); // Sin lectura local fiable no se muestra ninguna etiqueta.
            }
            android.app.Activity actividad = getActivity();
            if (actividad == null) return;
            actividad.runOnUiThread(() -> {
                if (!isAdded() || getView() == null || !pantallaActiva || turno != generacionLocales
                        || uid == null || !uid.equals(uidAutorizado)) return;
                preparacionesLocales = locales;
                if (ultimaVista != null) mostrar(ultimaVista);
            });
        });
    }

    /** IDs publicados o no publicados cuya preparacion local difiere de lo que hay en catalogo_publico. */
    private Set<String> idsConCambiosSinPublicar(Resultado datos) {
        Set<String> ids = new HashSet<>();
        if (datos == null || preparacionesLocales.isEmpty()) return ids;
        for (FilaCatalogo fila : datos.getFilas()) {
            CatalogoPreparacion local = preparacionesLocales.get(fila.getMaestro().getId());
            if (local == null || (fila.getEstado() != FilaCatalogo.Estado.PUBLICADO
                    && fila.getEstado() != FilaCatalogo.Estado.PREPARADO)) continue;
            if (new CatalogoFilaPreparacion(fila, local, null).hasCambiosLocales()) ids.add(fila.getMaestro().getId());
        }
        return ids;
    }

    @Override public void onResume() {
        super.onResume();
        // iniciar() es idempotente; no duplica los listeners registrados en onStart.
        iniciarLectura(false);
    }

    private Estado evaluarAcceso() {
        SessionManager session = SessionManager.getInstance();
        appPrincipal = null;
        authPrincipal = null;
        uidAutorizado = null;
        if (!session.haySesionActiva() || !"ADMIN".equals(session.getRol())) return Estado.SIN_ADMIN;
        try {
            // Recupera la app por defecto; no inicializa ni crea una app secundaria.
            appPrincipal = FirebaseApp.getInstance();
            String proyecto = appPrincipal.getOptions().getProjectId();
            if (!CatalogoAccesoLectura.PROYECTO_ESPERADO.equals(proyecto)) {
                return proyecto == null ? Estado.FIREBASE_NO_DISPONIBLE : Estado.PROYECTO_INCORRECTO;
            }
            authPrincipal = FirebaseAuth.getInstance(appPrincipal);
            FirebaseUser usuario = authPrincipal.getCurrentUser();
            uidAutorizado = usuario == null ? null : usuario.getUid();
            return CatalogoAccesoLectura.validar(session.haySesionActiva(), session.getRol(),
                    session.getUid(), proyecto, uidAutorizado, uidLectura);
        } catch (IllegalStateException e) {
            return Estado.FIREBASE_NO_DISPONIBLE;
        }
    }

    private boolean comprobarAcceso() {
        if (!pantallaActiva || recycler == null) return false;
        Estado acceso = evaluarAcceso();
        controles.setVisibility(acceso == Estado.PERMITIDO ? View.VISIBLE : View.GONE);
        if (acceso != Estado.PERMITIDO) {
            bloquearLectura(textoAcceso(acceso));
            return false;
        }
        return true;
    }

    private int textoAcceso(Estado acceso) {
        switch (acceso) {
            case PROYECTO_INCORRECTO: return R.string.catalogo_web_proyecto_incorrecto;
            case SIN_USUARIO_FIREBASE: return R.string.catalogo_web_sin_usuario_firebase;
            case UID_NO_COINCIDE:
            case USUARIO_CAMBIO: return R.string.catalogo_web_uid_no_coincide;
            case FIREBASE_NO_DISPONIBLE: return R.string.catalogo_web_firebase_no_disponible;
            default: return R.string.error_sin_permisos;
        }
    }

    private void bloquearLectura(int texto) {
        if (controlador != null) controlador.detener();
        controlador = null;
        uidLectura = null;
        adapter.actualizar(Collections.emptyList());
        controles.setVisibility(View.GONE);
        contador.setVisibility(View.GONE);
        recycler.setVisibility(View.GONE);
        progreso.setVisibility(View.GONE);
        incidencias.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        mensaje.setText(texto);
        mensaje.setVisibility(View.VISIBLE);
    }

    private void iniciarLectura(boolean esReintento) {
        if (!comprobarAcceso()) return;
        try {
            if (controlador == null) {
                FirebaseFirestore cliente = FirebaseFirestore.getInstance(appPrincipal);
                if (!CatalogoAccesoLectura.PROYECTO_ESPERADO.equals(cliente.getApp().getOptions().getProjectId())) {
                    bloquearLectura(R.string.catalogo_web_proyecto_incorrecto);
                    return;
                }
                uidLectura = uidAutorizado;
                controlador = new CatalogoLecturaControlador(
                        new CatalogoPublicoRepository(new CatalogoFuenteFirestore(cliente)));
                controlador.seleccionar(textoBusqueda, filtro);
            }
            if (esReintento) controlador.reintentar(this::mostrar);
            else controlador.iniciar(this::mostrar);
            observarAutenticacion();
        } catch (IllegalStateException e) {
            bloquearLectura(R.string.catalogo_web_firebase_no_disponible);
        }
    }

    private void observarAutenticacion() {
        if (!pantallaActiva || authPrincipal == null || listenerAuth != null) return;
        authObservada = authPrincipal;
        long turno = ++generacionAuth;
        listenerAuth = auth -> {
            if (!pantallaActiva || recycler == null || turno != generacionAuth) return;
            if (comprobarAcceso() && controlador == null) iniciarLectura(false);
        };
        authObservada.addAuthStateListener(listenerAuth);
    }

    private void aplicarFiltro() {
        if (controlador != null && comprobarAcceso()) controlador.seleccionar(textoBusqueda, filtro);
    }

    private void mostrar(CatalogoLecturaControlador.Vista vista) {
        if (!comprobarAcceso()) return;
        ultimaVista = vista;
        FiltradoLocal.Resultado filtrado = vista.getFiltrado();
        adapter.actualizar(filtrado.getFilas(), idsConCambiosSinPublicar(vista.getResultado()));
        contador.setVisibility(View.VISIBLE);
        contador.setText(getString(R.string.catalogo_web_contador_real, filtrado.getVisibles(), filtrado.getTotal()));
        recycler.setVisibility(filtrado.sinResultados() ? View.GONE : View.VISIBLE);
        progreso.setVisibility(vista.getEstado() == EstadoLectura.CARGANDO ? View.VISIBLE : View.GONE);
        reintentar.setVisibility(vista.permiteReintento() ? View.VISIBLE : View.GONE);
        Resultado datos = vista.getResultado();
        int textoVacio = vista.getVacio() == CatalogoLecturaControlador.Vacio.SIN_COINCIDENCIAS
                ? R.string.catalogo_web_sin_coincidencias_real
                : vista.getVacio() == CatalogoLecturaControlador.Vacio.SIN_DATOS_CONFIRMADOS
                ? R.string.catalogo_web_vacio_confirmado_real : R.string.catalogo_web_vacio_provisional_real;
        mensaje.setText(textoVacio);
        mensaje.setVisibility(filtrado.sinResultados() ? View.VISIBLE : View.GONE);
        StringBuilder detalle = new StringBuilder();
        if (datos != null) {
            agregarIncidencias(detalle, datos.getInventario(), "inventario_maestro");
            agregarIncidencias(detalle, datos.getPublicaciones(), "catalogo_publico");
            agregarResumenInvalidos(detalle, datos);
            for (CatalogoPublicoRepository.PublicacionSinMaestro huerfana : datos.getPublicacionesSinMaestro()) {
                agregarLinea(detalle, getString(huerfana.isConfirmada()
                        ? R.string.catalogo_web_huerfano_confirmado_real : R.string.catalogo_web_huerfano_provisional_real,
                        huerfana.getPublicacion().getId(), huerfana.getPublicacion().getNombre()));
            }
        }
        incidencias.setText(detalle.toString());
        incidencias.setVisibility(detalle.length() == 0 ? View.GONE : View.VISIBLE);
    }

    private void agregarIncidencias(StringBuilder detalle, Lectura<?> lectura, String coleccion) {
        Exception error = lectura.getError();
        if (error != null) {
            String descripcion = error instanceof FirebaseFirestoreException
                    && ((FirebaseFirestoreException) error).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED
                    ? getString(R.string.catalogo_web_permiso_denegado_real)
                    : ErroresFirestore.traducir(requireContext(), error);
            agregarLinea(detalle, getString(R.string.catalogo_web_error_coleccion_real, coleccion, descripcion));
        }
    }

    /** Resumen unico: los detalles de cada error salen en la tarjeta del producto. */
    private void agregarResumenInvalidos(StringBuilder detalle, Resultado datos) {
        List<String> rutas = new java.util.ArrayList<>();
        for (DocumentoInvalidoException i : datos.getInventario().getDocumentosInvalidos()) {
            rutas.add(i.getColeccion().getRuta() + "/" + i.getId());
        }
        for (DocumentoInvalidoException i : datos.getPublicaciones().getDocumentosInvalidos()) {
            rutas.add(i.getColeccion().getRuta() + "/" + i.getId());
        }
        if (rutas.isEmpty()) return;
        agregarLinea(detalle, getString(R.string.catalogo_web_documentos_con_error, rutas.size(),
                String.join(", ", rutas)));
    }

    private static void agregarLinea(StringBuilder texto, String linea) {
        if (texto.length() > 0) texto.append("\n");
        texto.append(linea);
    }

    private int idDelFiltro() {
        switch (filtro) {
            case SIN_PREPARAR: return R.id.catalogo_web_filtro_sin_preparar;
            case PUBLICADOS: return R.id.catalogo_web_filtro_publicados;
            default: return R.id.catalogo_web_filtro_todos;
        }
    }

    @Override public void onSaveInstanceState(@NonNull Bundle outState) {
        outState.putString(ESTADO_BUSQUEDA, textoBusqueda);
        outState.putString(ESTADO_FILTRO, filtro.name());
        super.onSaveInstanceState(outState);
    }

    private void detenerLectura() {
        ++generacionAuth;
        if (authObservada != null && listenerAuth != null) authObservada.removeAuthStateListener(listenerAuth);
        listenerAuth = null;
        authObservada = null;
        if (controlador != null) controlador.detener();
        controlador = null;
        uidLectura = null;
        uidAutorizado = null;
        authPrincipal = null;
        appPrincipal = null;
    }

    @Override public void onStop() {
        pantallaActiva = false;
        detenerLectura();
        super.onStop();
    }

    @Override public void onDestroyView() {
        pantallaActiva = false;
        detenerLectura();
        if (editBuscar != null && observadorBusqueda != null) editBuscar.removeTextChangedListener(observadorBusqueda);
        if (filtros != null) filtros.setOnCheckedStateChangeListener(null);
        if (reintentar != null) reintentar.setOnClickListener(null);
        if (recycler != null) recycler.setAdapter(null);
        adapter = null;
        ultimaVista = null;
        preparacionesLocales = Collections.emptyMap();
        ++generacionLocales;
        recycler = null;
        editBuscar = null;
        filtros = null;
        observadorBusqueda = null;
        controles = null;
        contador = null;
        mensaje = null;
        incidencias = null;
        progreso = null;
        reintentar = null;
        super.onDestroyView();
    }

    /** Fixtures conservados para pruebas anteriores. La pantalla real nunca invoca crear(). */
    public static final class DatosDemo {
        private DatosDemo() { }

        public static List<FilaCatalogo> crear() {
            return Collections.unmodifiableList(Arrays.asList(
                    new FilaCatalogo(maestro("01", "DEMO · Adaptador USB-C"), null, true),
                    filaPublica("1", "DEMO · Cargador portátil", "Accesorios DEMO", false, "disponible", false),
                    filaPublica("4", "DEMO · Cable Tipo C", "Cables DEMO", true, "disponible", true),
                    FilaCatalogo.noVerificable(maestro("99", "DEMO · Auriculares inalámbricos")),
                    filaPublica("5", "DEMO · Batería externa", "Energía DEMO", true, "agotado", false)
            ));
        }

        private static ProductoMaestroCatalogo maestro(String id, String nombre) {
            return new ProductoMaestroCatalogo(id, nombre, true);
        }

        private static FilaCatalogo filaPublica(String id, String nombre, String categoria,
                                               boolean activo, String disponibilidad, boolean destacado) {
            ProductoPublico publico = new ProductoPublico(id, nombre, nombre, categoria, "Marca DEMO",
                    Collections.emptyList(), "", disponibilidad, destacado, activo, 0.0, null);
            return new FilaCatalogo(maestro(id, nombre), publico, true);
        }
    }
}
