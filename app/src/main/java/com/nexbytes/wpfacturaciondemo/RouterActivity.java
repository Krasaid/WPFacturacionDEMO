package com.nexbytes.wpfacturaciondemo;

import android.content.Intent;
import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.nexbytes.wpfacturaciondemo.admin.AdminHomeActivity;
import com.nexbytes.wpfacturaciondemo.vendedor.VendedorHomeActivity;

public class RouterActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_router);
        WPApplication.getInstance().getVerificadorVersion().verificar();
        enrutarSegunRol();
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