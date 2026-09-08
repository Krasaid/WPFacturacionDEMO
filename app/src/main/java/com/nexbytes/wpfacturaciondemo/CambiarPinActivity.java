package com.nexbytes.wpfacturaciondemo;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.appcompat.app.AlertDialog;
import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseAuthRecentLoginRequiredException;
import com.google.firebase.auth.FirebaseUser;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.admin.GestionUsuariosRepository;
import com.nexbytes.wpfacturaciondemo.util.InsetsUtils;

public class CambiarPinActivity extends AppCompatActivity {

    public static final String EXTRA_VOLUNTARIO = "es_voluntario";

    private EditText editPinNuevo, editPinConfirmar;
    private Button btnGuardar;
    private ProgressBar progress;
    private boolean esVoluntario;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_cambiar_pin);
        InsetsUtils.aplicarInsetsCompletos(findViewById(android.R.id.content));

        esVoluntario = getIntent().getBooleanExtra(EXTRA_VOLUNTARIO, false);

        editPinNuevo = findViewById(R.id.edit_pin_nuevo);
        editPinConfirmar = findViewById(R.id.edit_pin_confirmar);
        btnGuardar = findViewById(R.id.btn_guardar_pin);
        progress = findViewById(R.id.progress_cambiar_pin);

        btnGuardar.setOnClickListener(v -> cambiarPin());

        getOnBackPressedDispatcher().addCallback(this, new OnBackPressedCallback(true) {
            @Override
            public void handleOnBackPressed() {
                if (esVoluntario) {
                    finish();
                } else {
                    mostrarAlertaSalida();
                }
            }
        });
    }

    private void cambiarPin() {
        String nuevo = editPinNuevo.getText().toString();
        String confirmar = editPinConfirmar.getText().toString();

        if (nuevo.length() < 6) {
            editPinNuevo.setError(getString(R.string.pin_minimo));
            return;
        }
        if (!nuevo.equals(confirmar)) {
            editPinConfirmar.setError(getString(R.string.pins_no_coinciden));
            return;
        }
        if (nuevo.equals(GestionUsuariosRepository.PIN_TEMPORAL)) {
            editPinNuevo.setError(getString(R.string.pin_no_puede_ser_temporal));
            return;
        }

        mostrarCargando(true);

        FirebaseUser user = FirebaseAuth.getInstance().getCurrentUser();
        if (user == null) {
            volverALogin();
            return;
        }

        user.updatePassword(nuevo)
                .addOnSuccessListener(v -> marcarComoCambiado(user.getUid()))
                .addOnFailureListener(e -> {
                    mostrarCargando(false);
                    if (e instanceof FirebaseAuthRecentLoginRequiredException) {
                        Toast.makeText(this, R.string.sesion_expirada_relogin, Toast.LENGTH_LONG).show();
                        volverALogin();
                    } else {
                        Toast.makeText(this, R.string.error_cambiar_pin, Toast.LENGTH_LONG).show();
                    }
                });
    }

    private void marcarComoCambiado(String uid) {
        FirebaseFirestore.getInstance().collection("usuarios").document(uid)
                .update("debe_cambiar_pin", false)
                .addOnSuccessListener(v -> {
                    SessionManager.getInstance().marcarPinCambiado();
                    Toast.makeText(this, R.string.pin_actualizado, Toast.LENGTH_SHORT).show();
                    irAlRouter();
                })
                .addOnFailureListener(e -> {
                    mostrarCargando(false);
                    SessionManager.getInstance().marcarPinCambiado();
                    irAlRouter();
                });
    }

    private void irAlRouter() {
        Intent intent = new Intent(this, RouterActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void volverALogin() {
        new AuthHelper().cerrarSesion();
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void mostrarAlertaSalida() {
        new AlertDialog.Builder(this)
                .setTitle(R.string.cambio_pin_obligatorio)
                .setMessage(R.string.debes_cambiar_pin_o_salir)
                .setPositiveButton(R.string.cerrar_sesion, (d, w) -> volverALogin())
                .setNegativeButton(R.string.cancelar, null)
                .show();
    }

    private void mostrarCargando(boolean cargando) {
        progress.setVisibility(cargando ? View.VISIBLE : View.GONE);
        btnGuardar.setEnabled(!cargando);
    }
}