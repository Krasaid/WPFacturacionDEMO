package com.nexbytes.wpfacturaciondemo;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

import androidx.appcompat.app.AppCompatActivity;

import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.auth.FirebaseUser;
import com.nexbytes.wpfacturaciondemo.admin.AdminHomeActivity;
import com.nexbytes.wpfacturaciondemo.vendedor.VendedorHomeActivity;

public class RouterActivity extends AppCompatActivity {

    /**
     * Para una Home restaurada sin sesión: Android mató el proceso y la sesión solo vive en memoria.
     * La Home debe llamarlo con super.onCreate(null), para que no se restauren sus fragments.
     */
    public static void recuperarSesion(Activity home) {
        Intent intent = new Intent(home, RouterActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        home.startActivity(intent);
        home.finish();
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_router);
        WPApplication.getInstance().getVerificadorVersion().verificar();
        if (SessionManager.getInstance().haySesionActiva()) {
            enrutarSegunRol();
        } else {
            recargarPerfil();
        }
    }

    /** El indicador de carga es el de activity_router. */
    private void recargarPerfil() {
        FirebaseUser usuario = FirebaseAuth.getInstance().getCurrentUser();
        if (usuario == null) {
            irALogin();
            return;
        }
        new AuthHelper().cargarPerfil(usuario.getUid(), new AuthHelper.LoginCallback() {
            @Override
            public void onExito(String rol) {
                if (!isDestroyed()) enrutarSegunRol();
            }

            @Override
            public void onError(String mensaje) {
                if (isDestroyed()) return;
                Toast.makeText(RouterActivity.this, mensaje, Toast.LENGTH_LONG).show();
                irALogin();
            }
        });
    }

    private void enrutarSegunRol() {
        SessionManager session = SessionManager.getInstance();

        if (!session.haySesionActiva()) {
            irALogin();
            return;
        }

        if (session.debeCambiarPin()) {
            Intent intent = new Intent(this, CambiarPinActivity.class);
            intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
            startActivity(intent);
            finish();
            return;
        }

        String rol = session.getRol(); // "ADMIN" o "VENDEDOR"
        Intent intent;

        if ("ADMIN".equals(rol)) {
            intent = new Intent(this, AdminHomeActivity.class);
        } else if ("VENDEDOR".equals(rol)) {
            intent = new Intent(this, VendedorHomeActivity.class);
        } else {
            irALogin();
            return;
        }

        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }

    private void irALogin() {
        Intent intent = new Intent(this, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        startActivity(intent);
        finish();
    }
}