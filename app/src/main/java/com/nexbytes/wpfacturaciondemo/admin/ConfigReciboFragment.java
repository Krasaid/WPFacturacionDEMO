package com.nexbytes.wpfacturaciondemo.admin;

import android.graphics.Bitmap;
import android.net.Uri;
import android.os.Bundle;
import android.text.Editable;
import android.text.TextWatcher;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import androidx.activity.result.ActivityResultLauncher;
import androidx.activity.result.contract.ActivityResultContracts;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;

import com.google.android.material.slider.Slider;
import com.google.android.material.switchmaterial.SwitchMaterial;
import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.inventario.InventarioRepository;
import com.nexbytes.wpfacturaciondemo.util.LogoTermicoUtils;

import java.io.IOException;
import java.util.Locale;

public class ConfigReciboFragment extends Fragment {

    private static final int ANCHO_TICKET = 32;

    private final ConfiguracionReciboRepository repository = new ConfiguracionReciboRepository();
    private EditText editCabecera, editPie;
    private SwitchMaterial switchVendedor, switchCarrito;
    private TextView txtVistaPrevia;

    private ImageView imgPreviewLogo;
    private LinearLayout contenedorUmbral;
    private Slider sliderUmbral;

    private Uri uriLogoSeleccionado;
    private Bitmap logoMonocromo;
    private String logoBase64Original = null; // En caso de que se obtenga el logo ya guardado

    private final ActivityResultLauncher<String> seleccionarImagen =
            registerForActivityResult(new ActivityResultContracts.GetContent(), uri -> {
                if (uri != null) procesarImagen(uri);
            });

    @Nullable
    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, @Nullable ViewGroup container, @Nullable Bundle savedInstanceState) {
        View view = inflater.inflate(R.layout.fragment_config_recibo, container, false);

        editCabecera = view.findViewById(R.id.edit_cabecera);
        editPie = view.findViewById(R.id.edit_pie);
        switchVendedor = view.findViewById(R.id.switch_vendedor);
        switchCarrito = view.findViewById(R.id.switch_carrito);
        txtVistaPrevia = view.findViewById(R.id.txt_vista_previa);

        imgPreviewLogo = view.findViewById(R.id.img_preview_logo);
        contenedorUmbral = view.findViewById(R.id.contenedor_umbral);
        sliderUmbral = view.findViewById(R.id.slider_umbral);

        Button btnSeleccionarLogo = view.findViewById(R.id.btn_seleccionar_logo);
        Button btnQuitarLogo = view.findViewById(R.id.btn_quitar_logo);
        Button btnGuardar = view.findViewById(R.id.btn_guardar_config);

        btnSeleccionarLogo.setOnClickListener(v -> seleccionarImagen.launch("image/*"));
        btnQuitarLogo.setOnClickListener(v -> quitarLogo());

        TextWatcher actualizador = new TextWatcher() {
            @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
            @Override public void afterTextChanged(Editable s) { actualizarVistaPrevia(); }
        };
        editCabecera.addTextChangedListener(actualizador);
        editPie.addTextChangedListener(actualizador);
        switchVendedor.setOnCheckedChangeListener((b, c) -> actualizarVistaPrevia());
        switchCarrito.setOnCheckedChangeListener((b, c) -> actualizarVistaPrevia());

        btnGuardar.setOnClickListener(v -> guardar());

        cargar();
        return view;
    }

    private void cargar() {
        repository.obtener(new ConfiguracionReciboRepository.ConfigCallback() {
            @Override
            public void onExito(ConfiguracionRecibo config) {
                if (!isAdded()) return;
                editCabecera.setText(config.getCabecera());
                editPie.setText(config.getPiePagina());
                switchVendedor.setChecked(config.isMostrarVendedor());
                switchCarrito.setChecked(config.isMostrarCarrito());

                logoBase64Original = config.getLogoBase64();
                if (logoBase64Original != null && !logoBase64Original.isEmpty()) {
                    logoMonocromo = LogoTermicoUtils.desdeBase64(logoBase64Original);
                    if (logoMonocromo != null) {
                        imgPreviewLogo.setImageBitmap(logoMonocromo);
                        imgPreviewLogo.setVisibility(View.VISIBLE);
                        contenedorUmbral.setVisibility(View.GONE); // No mostrar slider si viene desde BD
                    }
                }

                actualizarVistaPrevia();
            }

            @Override
            public void onError(Exception e) { }
        });
    }

    private void procesarImagen(Uri uri) {
        uriLogoSeleccionado = uri;
        regenerarLogo((int) sliderUmbral.getValue());

        imgPreviewLogo.setVisibility(View.VISIBLE);
        contenedorUmbral.setVisibility(View.VISIBLE);

        sliderUmbral.addOnChangeListener((slider, valor, fromUser) -> {
            if (fromUser) regenerarLogo((int) valor);
        });
    }

    private void regenerarLogo(int umbral) {
        try {
            logoMonocromo = LogoTermicoUtils.procesar(requireContext(), uriLogoSeleccionado, umbral);
            imgPreviewLogo.setImageBitmap(logoMonocromo);
        } catch (IOException e) {
            Toast.makeText(getContext(), R.string.error_procesar_imagen, Toast.LENGTH_LONG).show();
        }
    }

    private void quitarLogo() {
        uriLogoSeleccionado = null;
        logoMonocromo = null;
        logoBase64Original = null;

        imgPreviewLogo.setVisibility(View.GONE);
        contenedorUmbral.setVisibility(View.GONE);
        imgPreviewLogo.setImageBitmap(null);
    }

    private void actualizarVistaPrevia() {
        StringBuilder sb = new StringBuilder();

        for (String linea : editCabecera.getText().toString().split("\n")) {
            sb.append(centrar(linea)).append("\n");
        }
        sb.append(repetir('-', ANCHO_TICKET)).append("\n");

        sb.append("Coca Cola 600ml\n");
        sb.append("  2 x $1.25              $2.50\n");
        sb.append("Pan Bimbo\n");
        sb.append("  1 x $3.00              $3.00\n");
        sb.append(repetir('-', ANCHO_TICKET)).append("\n");
        sb.append(String.format(Locale.US, "%-20s%12s", "TOTAL:", "$5.50")).append("\n");

        if (switchVendedor.isChecked()) sb.append("Atendio: Vendedor Demo\n");
        if (switchCarrito.isChecked())  sb.append("Carrito: Ruta Norte\n");
        sb.append("06/09/2026  5:29 p.m.\n\n");

        for (String linea : editPie.getText().toString().split("\n")) {
            sb.append(centrar(linea)).append("\n");
        }

        txtVistaPrevia.setText(sb.toString());
    }

    private String centrar(String texto) {
        if (texto.length() >= ANCHO_TICKET) return texto;
        int espacios = (ANCHO_TICKET - texto.length()) / 2;
        return repetir(' ', espacios) + texto;
    }

    private String repetir(char c, int veces) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < veces; i++) sb.append(c);
        return sb.toString();
    }

    private void guardar() {
        String logoBase64 = null;

        if (logoMonocromo != null) {
            logoBase64 = LogoTermicoUtils.aBase64(logoMonocromo);

            if (logoBase64.length() > 700_000) {
                Toast.makeText(getContext(), R.string.logo_muy_grande, Toast.LENGTH_LONG).show();
                return;
            }
        }

        ConfiguracionRecibo config = new ConfiguracionRecibo();
        config.setCabecera(editCabecera.getText().toString().trim());
        config.setPiePagina(editPie.getText().toString().trim());
        config.setMostrarVendedor(switchVendedor.isChecked());
        config.setMostrarCarrito(switchCarrito.isChecked());
        config.setLogoBase64(logoBase64);

        repository.guardar(config, new InventarioRepository.SimpleCallback() {
            @Override public void onExito() {
                if (isAdded()) Toast.makeText(getContext(), R.string.config_guardada, Toast.LENGTH_SHORT).show();
            }
            @Override public void onError(String m) {
                if (isAdded()) Toast.makeText(getContext(), m, Toast.LENGTH_LONG).show();
            }
        });
    }
}