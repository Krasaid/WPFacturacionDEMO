package com.nexbytes.wpfacturaciondemo.version;

import android.os.Bundle;

import androidx.appcompat.app.AppCompatActivity;

import com.nexbytes.wpfacturaciondemo.R;

/**
 * Pantalla sin salidas: se abre limpiando la tarea, así que atrás cierra la app. Con noHistory no
 * se restaura al volver: se pasa otra vez por el login y se vuelve a comprobar la versión.
 */
public class BloqueoVersionActivity extends AppCompatActivity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_bloqueo_version);
    }
}
