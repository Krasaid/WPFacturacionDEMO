package com.nexbytes.wpfacturaciondemo;

import android.content.Intent;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ProgressBar;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;

import com.nexbytes.wpfacturaciondemo.util.InsetsUtils;

public class LoginActivity extends AppCompatActivity {

    private final AuthHelper authHelper = new AuthHelper();
    private EditText editIdentificador, editPin;
    private Button btnIngresar;
    private ProgressBar progressBar;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_login);
        InsetsUtils.aplicarInsetsCompletos(findViewById(android.R.id.content));

        editIdentificador = findViewById(R.id.edit_identificador);
        editPin = findViewById(R.id.edit_pin);
        btnIngresar = findViewById(R.id.btn_ingresar);
        progressBar = findViewById(R.id.progress_login);

        btnIngresar.setOnClickListener(v -> intentarLogin());
    }

    private void intentarLogin() {
        String identificador = editIdentificador.getText().toString();
        String pin = editPin.getText().toString();

        mostrarCargando(true);

        authHelper.iniciarSesion(identificador, pin, new AuthHelper.LoginCallback() {
            @Override
            public void onExito(String rol) {
                mostrarCargando(false);
                navegarAlRouter();
            }

            @Override
            public void onError(String mensaje) {
                mostrarCargando(false);
                Toast.makeText(LoginActivity.this, mensaje, Toast.LENGTH_LONG).show();
            }
        });
    }

    private void mostrarCargando(boolean cargando) {
        progressBar.setVisibility(cargando ? View.VISIBLE : View.GONE);
        btnIngresar.setEnabled(!cargando);
    }

    private void navegarAlRouter() {
        Intent intent = new Intent(LoginActivity.this, RouterActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}
