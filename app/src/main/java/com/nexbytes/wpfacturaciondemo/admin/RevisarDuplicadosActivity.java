package com.nexbytes.wpfacturaciondemo.admin;

import android.os.Bundle;
import android.view.View;
import android.widget.TextView;

import androidx.appcompat.app.AppCompatActivity;
import androidx.recyclerview.widget.LinearLayoutManager;
import androidx.recyclerview.widget.RecyclerView;

import com.google.android.material.appbar.MaterialToolbar;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.DuplicadosRepository;
import com.nexbytes.wpfacturaciondemo.inventario.GrupoDuplicados;
import com.nexbytes.wpfacturaciondemo.util.ErroresFirestore;
import com.nexbytes.wpfacturaciondemo.util.EstadoListaHelper;
import com.nexbytes.wpfacturaciondemo.util.InsetsUtils;

import java.util.List;

/** Admin: productos de inventario_maestro que parecen creados dos veces con distinto código. */
public class RevisarDuplicadosActivity extends AppCompatActivity {

    private final DuplicadosRepository repository = new DuplicadosRepository();
    private GruposDuplicadosAdapter adapter;
    private EstadoListaHelper estado;
    private TextView txtResumen;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_revisar_duplicados);

        MaterialToolbar toolbar = findViewById(R.id.toolbar_duplicados);
        InsetsUtils.aplicarInsetsConToolbar(findViewById(R.id.revisar_duplicados_raiz), toolbar);
        toolbar.setNavigationOnClickListener(v -> finish());

        RecyclerView recycler = findViewById(R.id.recycler_duplicados);
        recycler.setLayoutManager(new LinearLayoutManager(this));
        adapter = new GruposDuplicadosAdapter();
        recycler.setAdapter(adapter);

        estado = new EstadoListaHelper(findViewById(R.id.revisar_duplicados_raiz), recycler);
        txtResumen = findViewById(R.id.txt_resumen_duplicados);

        cargar();
    }

    private void cargar() {
        estado.mostrarCargando();
        txtResumen.setVisibility(View.GONE);

        repository.cargarRevision(new DuplicadosRepository.RevisionCallback() {
            @Override
            public void onExito(List<GrupoDuplicados> grupos) {
                if (isFinishing() || isDestroyed()) return;
                adapter.actualizar(grupos);
                if (grupos.isEmpty()) {
                    estado.mostrarVacio(R.string.sin_duplicados, R.drawable.ic_inventario);
                    return;
                }
                txtResumen.setText(getString(R.string.duplicados_resumen, grupos.size()));
                txtResumen.setVisibility(View.VISIBLE);
                estado.mostrarContenido();
            }

            @Override
            public void onError(Exception e) {
                if (isFinishing() || isDestroyed()) return;
                estado.mostrarError(ErroresFirestore.traducir(RevisarDuplicadosActivity.this, e),
                        RevisarDuplicadosActivity.this::cargar);
            }
        });
    }
}
