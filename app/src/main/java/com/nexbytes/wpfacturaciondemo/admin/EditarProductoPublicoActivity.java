package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.drawable.Drawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.View;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.widget.FrameLayout;
import android.widget.Button;
import android.widget.ImageView;
import android.widget.TextView;
import android.text.Editable;
import android.text.TextWatcher;

import androidx.activity.OnBackPressedCallback;
import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.PickVisualMediaRequest;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.appcompat.app.AppCompatActivity;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.widget.PopupMenu;
import androidx.appcompat.widget.SwitchCompat;
import androidx.core.view.MenuCompat;

import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.appbar.MaterialToolbar;
import com.google.android.material.dialog.MaterialAlertDialogBuilder;
import com.google.android.material.snackbar.Snackbar;
import com.google.android.material.textfield.MaterialAutoCompleteTextView;
import com.google.firebase.FirebaseApp;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.google.firebase.firestore.FirebaseFirestoreException;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.SessionManager;
import com.nexbytes.wpfacturaciondemo.catalogo.*;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.InsetsUtils;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;

/** Preparacion privada ADMIN. Firebase se utiliza exclusivamente para lectura inicial. */
public class EditarProductoPublicoActivity extends AppCompatActivity {
    public static final String EXTRA_ID = "catalogo_producto_id";
    private static final String ESTADO = "catalogo_preparacion_ui", UID = "catalogo_form_uid_origen";
    private static final String SUCIO = "catalogo_preparacion_sucio", GUARDADO = "catalogo_preparacion_guardado";
    private final Map<String, TextView> campos = new LinkedHashMap<>();
    private final AtomicBoolean revocado = new AtomicBoolean();
    private final Set<String> fotosValidas = new HashSet<>();
    private CatalogoPreparacion preparacion, restaurada;
    private CatalogoPreparacionRepository repositorio;
    private final CatalogoImagenProcesador imagenes = new CatalogoImagenProcesador();
    private CatalogoFormularioLectura lectura;
    private FirebaseApp app;
    private FirebaseAuth auth, authObservada;
    private FirebaseAuth.AuthStateListener listenerAuth;
    private String id, uidOrigen, estadoGuardado;
    private boolean activa, mostrando, ocupado, cargandoLocal, sucio, dialogoSalida;
    private long generacionMiniaturas, generacionAuth;
    private View formulario, progreso, reintentar;
    private TextView mensaje, estadoLocal, estadoRemoto, imagenRemota;
    private CatalogoGaleriaLayout fotos;
    private SwitchCompat disponible, destacado;
    private View agregar;
    private Button guardar, publicar, despublicar;
    private final Map<String, String> subidas = new HashMap<>(); // foto privada -> URL ya subida (reintentos)
    private Snackbar confirmacionGuardado;
    private PopupMenu menuFoto;
    private AlertDialog vistaFotoDialogo;
    private List<Uri> resultadoPendiente;
    private final ActivityResultLauncher<PickVisualMediaRequest> seleccionarUna =
            registerForActivityResult(new ActivityResultContracts.PickVisualMedia(), uri ->
                    recibirSeleccion(uri == null ? Collections.emptyList() : Collections.singletonList(uri)));
    private final ActivityResultLauncher<PickVisualMediaRequest> seleccionarDos =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(2), this::recibirSeleccion);
    private final ActivityResultLauncher<PickVisualMediaRequest> seleccionarTres =
            registerForActivityResult(new ActivityResultContracts.PickMultipleVisualMedia(3), this::recibirSeleccion);

    public static Intent crearIntent(Context context, String id) {
        if (!CatalogoFormularioLectura.idValido(id)) throw new IllegalArgumentException("ID original invalido");
        return new Intent(context, EditarProductoPublicoActivity.class).putExtra(EXTRA_ID, id);
    }

    @Override protected void onCreate(Bundle estado) {
        super.onCreate(estado);
        setContentView(R.layout.activity_editar_producto_publico);
        InsetsUtils.aplicarInsets(findViewById(R.id.catalogo_form_raiz));
        ((MaterialToolbar) findViewById(R.id.catalogo_form_toolbar)).setNavigationOnClickListener(v -> solicitarSalida());
        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override public void handleOnBackPressed() { solicitarSalida(); }
        });
        id = getIntent().getStringExtra(EXTRA_ID);
        if (estado != null) {
            uidOrigen = estado.getString(UID);
            Object valor = estado.getSerializable(ESTADO);
            if (valor instanceof CatalogoPreparacion && ((CatalogoPreparacion) valor).getId().equals(id)
                    && ((CatalogoPreparacion) valor).getUid().equals(uidOrigen)) restaurada = (CatalogoPreparacion) valor;
            sucio = estado.getBoolean(SUCIO);
            estadoGuardado = estado.getString(GUARDADO);
        }
        repositorio = new CatalogoPreparacionRepository(
                new File(getNoBackupFilesDir(), "catalogo_preparaciones/v1"),
                new CatalogoPreparacionJson(), imagenes);
        formulario = findViewById(R.id.catalogo_form_campos);
        progreso = findViewById(R.id.catalogo_form_cargando);
        reintentar = findViewById(R.id.catalogo_form_reintentar);
        mensaje = findViewById(R.id.catalogo_form_mensaje);
        estadoLocal = findViewById(R.id.catalogo_form_estado);
        estadoRemoto = findViewById(R.id.catalogo_preparacion_estado_remoto);
        imagenRemota = findViewById(R.id.catalogo_preparacion_imagen_remota);
        fotos = findViewById(R.id.catalogo_preparacion_fotos);
        registrarCampo("nombre", R.id.catalogo_form_nombre);
        registrarCampo("categoria", R.id.catalogo_form_categoria);
        registrarCampo("marca", R.id.catalogo_form_marca);
        ((MaterialAutoCompleteTextView) campos.get("categoria")).setSimpleItems(R.array.catalogo_form_categorias);
        disponible = findViewById(R.id.catalogo_preparacion_disponible);
        destacado = findViewById(R.id.catalogo_form_destacado);
        disponible.setOnCheckedChangeListener((button, valor) -> {
            disponible.setText(valor ? R.string.catalogo_preparacion_disponible : R.string.catalogo_preparacion_no_disponible);
            if (!mostrando && preparacion != null) {
                preparacion.getFormulario().editarTexto("disponibilidad", valor ? "disponible" : "agotado");
                cambio();
            }
        });
        destacado.setOnCheckedChangeListener((button, valor) -> {
            if (!mostrando && preparacion != null) { preparacion.getFormulario().editarDestacado(valor); cambio(); }
        });
        agregar = findViewById(R.id.catalogo_preparacion_agregar);
        guardar = findViewById(R.id.catalogo_preparacion_guardar);
        agregar.setOnClickListener(v -> abrirAgregarFotos());
        guardar.setOnClickListener(v -> guardarPreparacion());
        publicar = findViewById(R.id.catalogo_preparacion_publicar);
        publicar.setOnClickListener(v -> publicarPreparacion());
        despublicar = findViewById(R.id.catalogo_preparacion_despublicar);
        despublicar.setOnClickListener(v -> confirmarDespublicar());
        reintentar.setOnClickListener(v -> {
            if (lectura != null) lectura.detener();
            lectura = null;
            cargarLocal();
        });
    }

    private void registrarCampo(String clave, int recurso) {
        TextView campo = findViewById(recurso);
        campos.put(clave, campo);
        campo.addTextChangedListener(new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int start, int count, int after) { }
            @Override public void onTextChanged(CharSequence s, int start, int before, int count) { }
            @Override public void afterTextChanged(Editable s) {
                if (!mostrando && preparacion != null) {
                    preparacion.getFormulario().editarTexto(clave, s.toString());
                    cambio();
                }
            }
        });
    }

    @Override protected void onStart() {
        super.onStart();
        activa = true;
        if (verificarAcceso()) {
            if (preparacion == null) cargarLocal();
            else mostrarPreparacion();
        }
        observarAuth();
    }
    @Override protected void onResume() {
        super.onResume();
        if (verificarAcceso()) {
            if (preparacion == null) cargarLocal();
            else if (formulario.getVisibility() != View.VISIBLE) mostrarPreparacion();
            procesarResultadoPendiente();
        }
    }

    private boolean verificarAcceso() {
        if (!activa || isFinishing()) return false;
        if (!CatalogoFormularioLectura.idValido(id)) { bloquear(R.string.catalogo_form_id_invalido); return false; }
        if (preparacion != null && (!id.equals(preparacion.getId()) || !preparacion.getUid().equals(uidOrigen))) {
            bloquear(R.string.catalogo_form_id_invalido);
            return false;
        }
        SessionManager sesion = SessionManager.getInstance();
        try {
            app = FirebaseApp.getInstance();
            auth = FirebaseAuth.getInstance(app);
            FirebaseUser usuario = auth.getCurrentUser();
            CatalogoAccesoLectura.Estado permiso = CatalogoAccesoLectura.validar(sesion.haySesionActiva(),
                    sesion.getRol(), sesion.getUid(), app.getOptions().getProjectId(),
                    usuario == null ? null : usuario.getUid(), uidOrigen);
            if (permiso != CatalogoAccesoLectura.Estado.PERMITIDO) {
                bloquear(permiso == CatalogoAccesoLectura.Estado.PROYECTO_INCORRECTO
                        ? R.string.catalogo_web_proyecto_incorrecto
                        : permiso == CatalogoAccesoLectura.Estado.SIN_ADMIN ? R.string.error_sin_permisos
                        : R.string.catalogo_web_uid_no_coincide);
                return false;
            }
            if (revocado.get()) return false;
            uidOrigen = usuario.getUid();
            return true;
        } catch (IllegalStateException e) { bloquear(R.string.catalogo_web_firebase_no_disponible); return false; }
    }

    /** Se vuelve a contrastar la identidad antes de cada confirmacion en disco, incluso en segundo plano. */
    private boolean permitido(String uid) {
        if (revocado.get()) return false;
        try {
            FirebaseAuth actual = FirebaseAuth.getInstance();
            FirebaseUser user = actual.getCurrentUser();
            SessionManager s = SessionManager.getInstance();
            return uid.equals(user == null ? null : user.getUid())
                    && CatalogoAccesoLectura.validar(s.haySesionActiva(), s.getRol(), s.getUid(),
                    actual.getApp().getOptions().getProjectId(), user == null ? null : user.getUid(), uid)
                    == CatalogoAccesoLectura.Estado.PERMITIDO;
        } catch (IllegalStateException e) { return false; }
    }

    private void bloquear(int texto) {
        cerrarElementosTransitorios();
        revocado.set(true);
        ++generacionMiniaturas;
        resultadoPendiente = null;
        if (lectura != null) lectura.detener();
        lectura = null;
        formulario.setVisibility(View.GONE);
        fotos.removeAllViews();
        progreso.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        mensaje.setText(texto);
        mensaje.setVisibility(View.VISIBLE);
    }
    private void observarAuth() {
        if (auth == null || listenerAuth != null) return;
        authObservada = auth;
        long turno = ++generacionAuth;
        listenerAuth = instancia -> { if (activa && turno == generacionAuth) verificarAcceso(); };
        authObservada.addAuthStateListener(listenerAuth);
    }

    private void cargarLocal() {
        if (!verificarAcceso() || cargandoLocal || ocupado || preparacion != null) return;
        cargandoLocal = true;
        ocupacion(true);
        String uid = uidOrigen;
        CatalogoPreparacion recuperable = restaurada;
        CatalogoTrabajoLocal.IO.execute(() -> {
            CatalogoPreparacion local = null;
            Exception error = null;
            try {
                if (!permitido(uid)) throw new IOException("Sesion cambiada");
                if (recuperable != null) { repositorio.verificarFotos(recuperable); local = recuperable; }
                else local = repositorio.cargar(uid, id);
            } catch (Exception e) { error = e; }
            CatalogoPreparacion resultado = local;
            Exception fallo = error;
            runOnUiThread(() -> {
                cargandoLocal = false;
                ocupado = false;
                if (isDestroyed() || !permitido(uid)) return;
                restaurada = null;
                if (fallo != null) { errorLocal(fallo); return; }
                if (resultado != null) {
                    preparacion = resultado;
                    // El Bundle puede contener una consulta o edicion que nunca se guardo en disco.
                    if (recuperable == null) estadoGuardado = estado(resultado).name();
                    actualizarFotosValidas();
                    mostrarPreparacion();
                    procesarResultadoPendiente();
                } else cargarRemoto();
            });
        });
    }
    private void cargarRemoto() {
        if (!verificarAcceso() || preparacion != null || lectura != null) return;
        lectura = new CatalogoFormularioLectura(id,
                new CatalogoFormularioFuenteFirestore(FirebaseFirestore.getInstance(app)));
        lectura.iniciar((estado, datos, error) -> {
            if (!verificarAcceso() || preparacion != null) return;
            progreso.setVisibility(estado == CatalogoFormularioLectura.Estado.CARGANDO ? View.VISIBLE : View.GONE);
            if (estado == CatalogoFormularioLectura.Estado.LISTO) {
                preparacion = new CatalogoPreparacion(uidOrigen, datos);
                mostrarPreparacion();
                return;
            }
            if (estado == CatalogoFormularioLectura.Estado.ERROR) {
                String descripcion = error instanceof CatalogoDocumentoMapper.DocumentoInvalidoException ? error.getMessage()
                        : error instanceof FirebaseFirestoreException
                        && ((FirebaseFirestoreException) error).getCode() == FirebaseFirestoreException.Code.PERMISSION_DENIED
                        ? getString(R.string.catalogo_web_permiso_denegado_real) : ErroresFirestore.traducir(this, error);
                mensaje.setText(getString(R.string.catalogo_form_error_lectura, descripcion));
            } else mensaje.setText(estado == CatalogoFormularioLectura.Estado.MAESTRO_INEXISTENTE
                    ? R.string.catalogo_form_maestro_ausente : estado == CatalogoFormularioLectura.Estado.NO_VERIFICABLE
                    ? R.string.catalogo_form_no_verificado : R.string.catalogo_web_lectura_cargando_real);
            mensaje.setVisibility(View.VISIBLE);
            reintentar.setVisibility(estado == CatalogoFormularioLectura.Estado.CARGANDO ? View.GONE : View.VISIBLE);
        });
    }

    private CatalogoPreparacionValidador.Estado estado(CatalogoPreparacion p) {
        Set<String> ids = new HashSet<>();
        for (CatalogoFotoPreparacion f : p.getFotos()) ids.add(f.getId());
        return CatalogoPreparacionValidador.estado(p, ids);
    }
    private void actualizarFotosValidas() {
        fotosValidas.clear();
        for (CatalogoFotoPreparacion f : preparacion.getFotos()) fotosValidas.add(f.getId());
    }
    private void mostrarPreparacion() {
        if (preparacion == null || revocado.get()) return;
        mostrando = true;
        CatalogoFormularioBorrador f = preparacion.getFormulario();
        List<String> categorias = new ArrayList<>(java.util.Arrays.asList(getResources().getStringArray(R.array.catalogo_form_categorias)));
        if (!f.getTexto("categoria").isEmpty() && !categorias.contains(f.getTexto("categoria"))) categorias.add(f.getTexto("categoria"));
        ((MaterialAutoCompleteTextView) campos.get("categoria")).setSimpleItems(categorias.toArray(new String[0]));
        for (Map.Entry<String, TextView> entrada : campos.entrySet()) {
            String valor = f.getTexto(entrada.getKey());
            if (entrada.getValue() instanceof MaterialAutoCompleteTextView)
                ((MaterialAutoCompleteTextView) entrada.getValue()).setText(valor, false);
            else entrada.getValue().setText(valor);
        }
        disponible.setChecked("disponible".equals(f.getTexto("disponibilidad")));
        disponible.setText(disponible.isChecked() ? R.string.catalogo_preparacion_disponible : R.string.catalogo_preparacion_no_disponible);
        destacado.setChecked(f.isDestacado());
        ((TextView) findViewById(R.id.catalogo_form_id)).setText(getString(R.string.catalogo_web_id, id));
        int remoto = f.getEstadoEditorial() == FilaCatalogo.Estado.SIN_PREPARAR ? R.string.catalogo_ux_sin_publicar
                : f.getEstadoEditorial() == FilaCatalogo.Estado.PUBLICADO ? R.string.catalogo_ux_publicado
                : f.getEstadoEditorial() == FilaCatalogo.Estado.PREPARADO ? R.string.catalogo_ux_preparado_remoto
                : R.string.catalogo_ux_no_verificable;
        estadoRemoto.setText(getString(R.string.catalogo_ux_estado_web, getString(remoto)));
        despublicar.setVisibility(f.getEstadoEditorial() == FilaCatalogo.Estado.PUBLICADO ? View.VISIBLE : View.GONE);
        imagenRemota.setVisibility(f.getTexto("imagen").isEmpty() ? View.GONE : View.VISIBLE);
        mostrando = false;
        formulario.setVisibility(View.VISIBLE);
        mensaje.setVisibility(View.GONE);
        reintentar.setVisibility(View.GONE);
        mostrarFotos();
        actualizarEstado();
        ocupacion(ocupado);
    }
    private void cambio() { sucio = true; actualizarEstado(); }
    private void actualizarEstado() {
        if (preparacion == null) return;
        String estado = CatalogoPreparacionValidador.estado(preparacion, fotosValidas).name();
        estadoLocal.setText(getString(R.string.catalogo_preparacion_estado, estado));
        TextView pendientes = findViewById(R.id.catalogo_ux_cambios_pendientes);
        pendientes.setVisibility(sucio || estadoGuardado == null ? View.VISIBLE : View.GONE);
        pendientes.setText(sucio ? R.string.catalogo_preparacion_sin_guardar : R.string.catalogo_ux_sin_guardar);
    }
    private void ocupacion(boolean valor) {
        ocupado = valor;
        progreso.setVisibility(valor ? View.VISIBLE : View.GONE);
        for (TextView campo : campos.values()) campo.setEnabled(!valor);
        disponible.setEnabled(!valor);
        destacado.setEnabled(!valor);
        guardar.setEnabled(!valor && preparacion != null && !revocado.get());
        publicar.setEnabled(!valor && preparacion != null && !revocado.get());
        despublicar.setEnabled(!valor && preparacion != null && !revocado.get());
        int cantidad = preparacion == null ? 0 : preparacion.getFotos().size();
        if (agregar != null) {
            agregar.setEnabled(!valor && preparacion != null && cantidad < 3);
            agregar.setAlpha(agregar.isEnabled() ? 1f : 0.45f);
        }
        for (int i = 0; i < fotos.getChildCount(); i++) {
            View tarjeta = fotos.getChildAt(i);
            View menu = tarjeta.findViewById(R.id.catalogo_foto_menu);
            if (menu != null) menu.setEnabled(!valor);
            View imagen = tarjeta.findViewById(R.id.catalogo_foto_imagen);
            if (imagen != null) imagen.setEnabled(!valor);
        }
    }
    private void guardarPreparacion() {
        if (!verificarAcceso() || ocupado || preparacion == null) return;
        ejecutarGuardado(preparacion.copiar(), () -> {
            mostrarConfirmacionGuardado();
            finish();
        });
    }
    /** Guarda en disco, sube las fotos al Worker y escribe catalogo_publico. Reintentar reutiliza fotos ya subidas. */
    private void publicarPreparacion() {
        if (!verificarAcceso() || ocupado || preparacion == null) return;
        if (estado(preparacion) != CatalogoPreparacionValidador.Estado.PREPARADO) {
            mensaje.setText(R.string.catalogo_publicar_incompleta);
            mensaje.setVisibility(View.VISIBLE);
            return;
        }
        mensaje.setVisibility(View.GONE);
        ocupacion(true);
        CatalogoPreparacion copia = preparacion.copiar();
        String uid = copia.getUid();
        CatalogoPublicador publicador = new CatalogoPublicador(FirebaseFirestore.getInstance(app), repositorio, imagenes);
        CatalogoTrabajoLocal.IO.execute(() -> {
            CatalogoPreparacion guardada = null;
            Exception error = null;
            try {
                CatalogoPreparacion base = repositorio.guardar(copia, () -> permitido(uid));
                CatalogoPublicador.Resultado r = publicador.publicar(base, subidas, () -> permitido(uid),
                        paso -> runOnUiThread(() -> { if (!isDestroyed()) publicar.setText(paso); }));
                // La portada publicada pasa a ser la referencia local para no borrarla ni republicarla de mas.
                CatalogoPreparacion actualizada = base.copiar();
                actualizada.getFormulario().editarTexto("imagen", r.imagenPrincipal);
                actualizada.getFormulario().establecerImagenes(r.imagenes);
                // Linea base para "Cambios sin publicar": que URL corresponde a cada foto local y en que orden.
                actualizada.registrarPublicacion(r.fotosPublicadas);
                guardada = repositorio.guardar(actualizada, () -> permitido(uid));
            } catch (Exception e) { error = e; }
            CatalogoPreparacion resultado = guardada;
            Exception fallo = error;
            runOnUiThread(() -> {
                ocupado = false;
                if (isDestroyed() || !permitido(uid)) return;
                if (fallo != null) {
                    ocupacion(false);
                    publicar.setText(R.string.catalogo_publicar_reintentar);
                    mensaje.setText(getString(R.string.catalogo_publicar_error, mensajePublicacion(fallo)));
                    mensaje.setVisibility(View.VISIBLE);
                    return;
                }
                subidas.clear();
                preparacion = resultado;
                sucio = false;
                estadoGuardado = estado(resultado).name();
                actualizarFotosValidas();
                publicar.setText(R.string.catalogo_publicar);
                mostrarPreparacion();
                setResult(RESULT_OK, new Intent().putExtra("id", id).putExtra("accion", "publicado").putExtra("estado_local", estadoGuardado));
                Snackbar.make(findViewById(R.id.catalogo_form_raiz), R.string.catalogo_publicar_ok, Snackbar.LENGTH_LONG).show();
            });
        });
    }
    private void confirmarDespublicar() {
        if (!verificarAcceso() || ocupado || preparacion == null) return;
        vistaFotoDialogo = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.catalogo_despublicar)
                .setMessage(R.string.catalogo_despublicar_confirmar)
                .setPositiveButton(R.string.catalogo_despublicar, (d, w) -> despublicarProducto())
                .setNegativeButton(R.string.catalogo_form_continuar, null).show();
    }
    /** Pone activo=false; el documento y las fotos se conservan. */
    private void despublicarProducto() {
        if (!verificarAcceso() || ocupado || preparacion == null) return;
        mensaje.setVisibility(View.GONE);
        ocupacion(true);
        String uid = preparacion.getUid();
        CatalogoPublicador publicador = new CatalogoPublicador(FirebaseFirestore.getInstance(app), repositorio, imagenes);
        CatalogoTrabajoLocal.IO.execute(() -> {
            Exception error = null;
            try { publicador.despublicar(id); } catch (Exception e) { error = e; }
            Exception fallo = error;
            runOnUiThread(() -> {
                ocupado = false;
                if (isDestroyed() || !permitido(uid)) return;
                if (fallo != null) {
                    ocupacion(false);
                    mensaje.setText(getString(R.string.catalogo_publicar_error, mensajePublicacion(fallo)));
                    mensaje.setVisibility(View.VISIBLE);
                    return;
                }
                setResult(RESULT_OK, new Intent().putExtra("id", id).putExtra("accion", "despublicado"));
                finish();
            });
        });
    }
    private String mensajePublicacion(Exception e) {
        if (e instanceof CatalogoWorkerClient.HttpException) {
            int codigo = ((CatalogoWorkerClient.HttpException) e).codigo;
            if (codigo == 401 || codigo == 403) return getString(R.string.catalogo_publicar_no_autorizado);
            if (codigo == 413 || codigo == 415) return getString(R.string.catalogo_publicar_foto_invalida);
        }
        return e.getMessage() == null || e.getMessage().isEmpty() ? getString(R.string.catalogo_preparacion_error_local) : e.getMessage();
    }
    private void mostrarConfirmacionGuardado() {
        if (confirmacionGuardado != null) confirmacionGuardado.dismiss();
        boolean nota = getResources().getConfiguration().screenWidthDp >= 360
                && getResources().getConfiguration().fontScale <= 1.3f;
        confirmacionGuardado = Snackbar.make(findViewById(R.id.catalogo_form_raiz),
                nota ? R.string.catalogo_ux_guardado_nota : R.string.catalogo_ux_guardado, Snackbar.LENGTH_LONG);
        // El ancla sigue los insets de barras y teclado aplicados al contenido, sin depender del scroll.
        confirmacionGuardado.setAnchorView(findViewById(R.id.catalogo_ux_snackbar_ancla));
        confirmacionGuardado.setAnchorViewLayoutListenerEnabled(true);
        confirmacionGuardado.setGestureInsetBottomIgnored(true);
        confirmacionGuardado.setTextMaxLines(4);
        confirmacionGuardado.show();
    }
    private void ejecutarGuardado(CatalogoPreparacion copia, Runnable despues) {
        ocupacion(true);
        String uid = copia.getUid();
        CatalogoTrabajoLocal.IO.execute(() -> {
            CatalogoPreparacion guardada = null;
            Exception error = null;
            try { guardada = repositorio.guardar(copia, () -> permitido(uid)); }
            catch (Exception e) { error = e; }
            CatalogoPreparacion resultado = guardada;
            Exception fallo = error;
            runOnUiThread(() -> {
                ocupado = false;
                if (isDestroyed() || !permitido(uid)) return;
                if (fallo != null) { errorLocal(fallo); return; }
                preparacion = resultado;
                sucio = false;
                estadoGuardado = estado(resultado).name();
                actualizarFotosValidas();
                mostrarPreparacion();
                if (activa && verificarAcceso()) {
                    setResult(RESULT_OK, new Intent()
                            .putExtra("id", id)
                            .putExtra("accion", "guardado")
                            .putExtra("estado_local", estadoGuardado));
                    despues.run();
                }
            });
        });
    }

    private void abrirSelector(boolean multiple, String sustituir) {
        if (!verificarAcceso() || ocupado || preparacion == null) return;
        if (sustituir == null && preparacion.getFotos().size() >= 3) return;
        CatalogoPreparacion copia = preparacion.copiar();
        copia.iniciarSeleccion(UUID.randomUUID().toString(), sustituir);
        // Checkpoint privado antes de abrir otra Activity. No se persisten URI ni bitmaps.
        ejecutarGuardado(copia, () -> {
            PickVisualMediaRequest peticion = new PickVisualMediaRequest.Builder()
                    .setMediaType(ActivityResultContracts.PickVisualMedia.ImageOnly.INSTANCE).build();
            try {
                int libres = 3 - preparacion.getFotos().size();
                if (!multiple || sustituir != null || libres == 1) seleccionarUna.launch(peticion);
                else if (libres == 2) seleccionarDos.launch(peticion);
                else seleccionarTres.launch(peticion);
            } catch (RuntimeException e) { errorLocal(e); }
        });
    }
    private void recibirSeleccion(List<Uri> uris) {
        resultadoPendiente = new ArrayList<>(uris);
        procesarResultadoPendiente();
    }
    private void procesarResultadoPendiente() {
        if (resultadoPendiente == null || preparacion == null || ocupado || !activa || !verificarAcceso()) return;
        List<Uri> uris = new ArrayList<>(new LinkedHashSet<>(resultadoPendiente));
        resultadoPendiente = null;
        if (preparacion.getSeleccionToken() == null) return; // Resultado repetido o de otra operacion.
        if (uris.isEmpty()) {
            CatalogoPreparacion copia = preparacion.copiar();
            copia.terminarSeleccion();
            ejecutarGuardado(copia, () -> { });
            return;
        }
        int maximo = preparacion.getSustitucion() == null ? 3 - preparacion.getFotos().size() : 1;
        if (uris.size() > maximo || uris.contains(null)) { errorLocal(new IOException("Maximo tres fotografias")); return; }
        ocupacion(true);
        CatalogoPreparacion base = preparacion.copiar();
        String uid = base.getUid();
        // Se consume el permiso temporal del resultado y se copia ahora. No se conserva el URI
        // ni se adquieren permisos permanentes; una importacion cortada requiere volver a seleccionar.
        CatalogoTrabajoLocal.IO.execute(() -> {
            CatalogoPreparacion resultado = null;
            Exception error = null;
            try {
                CatalogoPreparacion disco = repositorio.cargar(uid, id);
                if (disco == null || !base.getSeleccionToken().equals(disco.getSeleccionToken())) throw new IOException("Seleccion anterior");
                List<CatalogoFotoPreparacion> nuevas = new ArrayList<>();
                for (Uri uri : uris) {
                    if (!"content".equals(uri.getScheme())) throw new IOException("Resultado invalido");
                    try (InputStream in = getContentResolver().openInputStream(uri)) {
                        nuevas.add(repositorio.importar(base, in, () -> permitido(uid)));
                    }
                }
                CatalogoPreparacion candidata = CatalogoSeleccionFotos.aplicar(base, nuevas);
                resultado = repositorio.guardar(candidata, () -> permitido(uid));
            } catch (Exception e) { error = e; }
            CatalogoPreparacion guardada = resultado;
            Exception fallo = error;
            runOnUiThread(() -> {
                ocupado = false;
                if (isDestroyed() || !permitido(uid)) return;
                if (fallo != null) { errorLocal(fallo); return; }
                preparacion = guardada;
                sucio = false;
                estadoGuardado = estado(guardada).name();
                actualizarFotosValidas();
                mostrarPreparacion();
            });
        });
    }

    private void abrirAgregarFotos() {
        if (!verificarAcceso() || ocupado || preparacion == null || preparacion.getFotos().size() >= 3) return;
        if (preparacion.getFotos().size() == 2) { abrirSelector(false, null); return; }
        vistaFotoDialogo = new MaterialAlertDialogBuilder(this).setTitle(R.string.catalogo_ux_agregar_fotos)
                .setItems(new String[]{getString(R.string.catalogo_ux_una_foto), getString(R.string.catalogo_ux_varias_fotos)},
                        (dialog, opcion) -> abrirSelector(opcion == 1, null)).show();
    }
    private void mostrarFotos() {
        long turno = ++generacionMiniaturas;
        fotos.removeAllViews();
        agregar = null;
        CatalogoPreparacion copia = preparacion.copiar();
        ((TextView) findViewById(R.id.catalogo_ux_fotos_contador))
                .setText(getString(R.string.catalogo_ux_contador_fotos, copia.getFotos().size()));
        int indice = 0;
        for (CatalogoFotoPreparacion foto : copia.getFotos()) {
            View tarjeta = getLayoutInflater().inflate(R.layout.item_catalogo_foto_preparacion, fotos, false);
            ImageView vista = tarjeta.findViewById(R.id.catalogo_foto_imagen);
            boolean principal = foto.getId().equals(copia.getPrincipal());
            vista.setContentDescription(getString(R.string.catalogo_ux_foto_descripcion, ++indice,
                    principal ? getString(R.string.catalogo_ux_foto_principal_descripcion) : ""));
            TextView titulo = tarjeta.findViewById(R.id.catalogo_foto_etiqueta);
            titulo.setText(R.string.catalogo_ux_principal);
            titulo.setVisibility(principal ? View.VISIBLE : View.GONE);
            tarjeta.findViewById(R.id.catalogo_foto_menu).setOnClickListener(v -> mostrarMenuFoto(v, foto, vista));
            vista.setOnClickListener(v -> verFotografia(vista));
            fotos.addView(tarjeta);
            CatalogoTrabajoLocal.IO.execute(() -> {
                Bitmap miniatura = null;
                try { miniatura = imagenes.miniatura(repositorio.archivo(copia, foto)); }
                catch (IOException ignorada) { }
                Bitmap resultado = miniatura;
                runOnUiThread(() -> {
                    if (isDestroyed() || turno != generacionMiniaturas || !permitido(copia.getUid())) {
                        if (resultado != null) resultado.recycle();
                        return;
                    }
                    if (resultado != null) vista.setImageBitmap(resultado);
                    else {
                        fotosValidas.remove(foto.getId());
                        titulo.setText(R.string.catalogo_preparacion_foto_error);
                        titulo.setVisibility(View.VISIBLE);
                        vista.setContentDescription(getString(R.string.catalogo_preparacion_foto_error));
                        actualizarEstado();
                    }
                });
            });
        }
        if (copia.getFotos().size() < 3) {
            agregar = getLayoutInflater().inflate(R.layout.item_catalogo_agregar_foto, fotos, false);
            agregar.setOnClickListener(v -> abrirAgregarFotos());
            fotos.addView(agregar);
        }
        ocupacion(ocupado);
    }
    private void mostrarMenuFoto(View ancla, CatalogoFotoPreparacion foto, ImageView imagen) {
        if (!verificarAcceso() || ocupado) return;
        if (menuFoto != null) menuFoto.dismiss();
        menuFoto = new PopupMenu(this, ancla);
        menuFoto.inflate(R.menu.menu_catalogo_foto);
        menuFoto.getMenu().findItem(R.id.catalogo_foto_principal)
                .setVisible(!foto.getId().equals(preparacion.getPrincipal()));
        MenuCompat.setGroupDividerEnabled(menuFoto.getMenu(), true);
        SpannableString eliminar = new SpannableString(getString(R.string.catalogo_ux_eliminar_foto));
        eliminar.setSpan(new ForegroundColorSpan(androidx.core.content.ContextCompat.getColor(this,
                R.color.rojo_texto)), 0, eliminar.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        menuFoto.getMenu().findItem(R.id.catalogo_foto_eliminar).setTitle(eliminar);
        menuFoto.setForceShowIcon(true);
        menuFoto.setOnMenuItemClickListener(item -> {
            if (!verificarAcceso() || ocupado) return false;
            int accion = item.getItemId();
            if (accion == R.id.catalogo_foto_ver) verFotografia(imagen);
            else if (accion == R.id.catalogo_foto_principal) {
                preparacion.elegirPrincipal(foto.getId()); cambio(); mostrarFotos();
            } else if (accion == R.id.catalogo_foto_sustituir) abrirSelector(false, foto.getId());
            else if (accion == R.id.catalogo_foto_eliminar) {
                preparacion.eliminar(foto.getId()); cambio(); mostrarFotos(); ocupacion(false);
            } else return false;
            return true;
        });
        menuFoto.show();
    }
    private void verFotografia(ImageView miniatura) {
        if (!verificarAcceso() || ocupado) return;
        MaterialAlertDialogBuilder dialogo = new MaterialAlertDialogBuilder(this)
                .setTitle(R.string.catalogo_ux_ver_foto).setPositiveButton(R.string.catalogo_ux_cerrar, null);
        Drawable contenido = miniatura.getDrawable();
        if (contenido == null) dialogo.setMessage(android.text.TextUtils.equals(miniatura.getContentDescription(),
                getString(R.string.catalogo_preparacion_foto_error)) ? R.string.catalogo_preparacion_foto_error
                : R.string.catalogo_ux_foto_cargando);
        else {
            ImageView completa = new ImageView(this);
            completa.setScaleType(ImageView.ScaleType.FIT_CENTER);
            completa.setContentDescription(miniatura.getContentDescription());
            completa.setImageDrawable(contenido.getConstantState() == null ? contenido
                    : contenido.getConstantState().newDrawable(getResources()));
            FrameLayout marco = new FrameLayout(this);
            int alto = Math.min(getResources().getDimensionPixelSize(R.dimen.catalogo_ux_vista_foto_alto),
                    getResources().getDisplayMetrics().heightPixels / 2);
            marco.addView(completa, new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, alto));
            dialogo.setView(marco);
        }
        vistaFotoDialogo = dialogo.show();
    }
    private void cerrarElementosTransitorios() {
        if (confirmacionGuardado != null) { confirmacionGuardado.dismiss(); confirmacionGuardado = null; }
        if (menuFoto != null) { menuFoto.dismiss(); menuFoto = null; }
        if (vistaFotoDialogo != null) { vistaFotoDialogo.dismiss(); vistaFotoDialogo = null; }
    }
    private void errorLocal(Exception error) {
        if (confirmacionGuardado != null) confirmacionGuardado.dismiss();
        ocupacion(false);
        String detalle = error.getMessage() == null ? "" : error.getMessage();
        int texto = error instanceof CatalogoImagenProcesador.HeicNoSoportadoException ? R.string.catalogo_foto_heic_no_soportado
                : detalle.contains("Espacio") ? R.string.catalogo_preparacion_sin_espacio
                : detalle.contains("Maximo") ? R.string.catalogo_preparacion_maximo
                : R.string.catalogo_preparacion_error_local;
        mensaje.setText(texto);
        mensaje.setVisibility(View.VISIBLE);
        reintentar.setVisibility(preparacion == null ? View.VISIBLE : View.GONE);
    }
    private void solicitarSalida() {
        if (ocupado) { mensaje.setText(R.string.catalogo_preparacion_espera); mensaje.setVisibility(View.VISIBLE); return; }
        if (!sucio) { finish(); return; }
        if (dialogoSalida) return;
        dialogoSalida = true;
        new MaterialAlertDialogBuilder(this).setTitle(R.string.catalogo_form_salir_titulo)
                .setMessage(R.string.catalogo_preparacion_salir)
                .setPositiveButton(R.string.catalogo_preparacion_guardar, (dialog, which) -> {
                    if (verificarAcceso() && preparacion != null) ejecutarGuardado(preparacion.copiar(), this::finish);
                })
                .setNeutralButton(R.string.catalogo_form_descartar, (dialog, which) -> finish())
                .setNegativeButton(R.string.catalogo_form_continuar, null)
                .setOnDismissListener(dialog -> dialogoSalida = false).show();
    }
    @Override protected void onSaveInstanceState(Bundle estado) {
        // Solo valores de formulario y referencias pequenas; nunca fotografias ni bitmaps.
        if (!ocupado && preparacion != null) estado.putSerializable(ESTADO, preparacion.copiar());
        estado.putString(UID, uidOrigen);
        estado.putBoolean(SUCIO, !ocupado && sucio);
        estado.putString(GUARDADO, estadoGuardado);
        super.onSaveInstanceState(estado);
    }
    @Override protected void onStop() {
        cerrarElementosTransitorios();
        activa = false;
        ++generacionAuth;
        if (authObservada != null && listenerAuth != null) authObservada.removeAuthStateListener(listenerAuth);
        listenerAuth = null;
        authObservada = null;
        if (lectura != null) lectura.detener();
        lectura = null;
        super.onStop();
    }
    @Override protected void onDestroy() {
        ++generacionMiniaturas;
        super.onDestroy();
    }
}
