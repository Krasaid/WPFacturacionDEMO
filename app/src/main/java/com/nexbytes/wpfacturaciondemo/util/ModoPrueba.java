package com.nexbytes.wpfacturaciondemo.util;

import android.app.Activity;
import android.app.Application;
import android.content.Context;
import android.graphics.Typeface;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.LayerDrawable;
import android.os.Bundle;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.ColorRes;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.StringRes;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.Insets;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;

import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.auth.FirebaseAuth;
import com.google.firebase.firestore.FirebaseFirestore;
import com.nexbytes.wpfacturaciondemo.BuildConfig;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

/**
 * App de debug conectada a los emuladores de Firebase, que es lo normal en debug salvo con
 * -PwpProduccion=true. En release BuildConfig.USAR_EMULADOR es false y nada de esto se ejecuta.
 * Ver docs/pruebas-emulador.md.
 */
public final class ModoPrueba {

    private static final String PROYECTO = "demo-wpfacturacion";
    private static final String ID_APP_FALSO = "1:000000000000:android:0000000000000000";
    private static final String CLAVE_FALSA = "clave-falsa-solo-emulador";
    private static final int PUERTO_FIRESTORE = 8080;
    private static final int PUERTO_AUTH = 9099;
    private static final Set<String> HOSTS_LOCALES =
            new HashSet<>(Arrays.asList("10.0.2.2", "127.0.0.1", "localhost"));

    private ModoPrueba() {}

    /**
     * Reemplaza la instancia por defecto, que FirebaseInitProvider ya creó con google-services.json
     * antes de Application.onCreate. Llamarlo antes de cualquier otro uso de Firebase.
     */
    public static void conectar(Context contexto) {
        String host = BuildConfig.EMULADOR_HOST;
        if (!HOSTS_LOCALES.contains(host)) {
            throw new IllegalStateException("Host de emulador no permitido: " + host);
        }
        if (!FirebaseApp.getApps(contexto).isEmpty()) FirebaseApp.getInstance().delete();
        FirebaseApp.initializeApp(contexto, new FirebaseOptions.Builder()
                .setProjectId(PROYECTO)
                .setApplicationId(ID_APP_FALSO)
                .setApiKey(CLAVE_FALSA)
                .build());
        FirebaseFirestore.getInstance().useEmulator(host, PUERTO_FIRESTORE);
        conectarAuth(FirebaseAuth.getInstance());
    }

    /** Para instancias de Auth distintas de la de por defecto. Fuera del modo prueba no hace nada. */
    public static void conectarAuth(FirebaseAuth auth) {
        if (BuildConfig.USAR_EMULADOR) auth.useEmulator(BuildConfig.EMULADOR_HOST, PUERTO_AUTH);
    }

    /**
     * Franja fija arriba de cada pantalla que dice a qué base escribe la app de debug: amarilla en
     * modo prueba, roja cuando es producción.
     */
    public static final class Aviso implements Application.ActivityLifecycleCallbacks {

        private static final String ETIQUETA = "aviso_entorno";
        private static final int ALTO_DP = 22;

        @StringRes private final int texto;
        @ColorRes private final int fondo;
        @ColorRes private final int colorTexto;

        public Aviso(@StringRes int texto, @ColorRes int fondo, @ColorRes int colorTexto) {
            this.texto = texto;
            this.fondo = fondo;
            this.colorTexto = colorTexto;
        }

        @Override
        public void onActivityStarted(@NonNull Activity activity) {
            ViewGroup decor = (ViewGroup) activity.getWindow().getDecorView();
            View contenido = activity.findViewById(android.R.id.content);
            if (contenido == null || decor.findViewWithTag(ETIQUETA) != null) return;

            int alto = Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, ALTO_DP,
                    activity.getResources().getDisplayMetrics()));
            TextView franja = new TextView(activity);
            franja.setTag(ETIQUETA);
            franja.setText(texto);
            int tinta = ContextCompat.getColor(activity, colorTexto);
            franja.setTextColor(tinta);
            // Línea inferior del color del texto: separa la franja de una toolbar del mismo color
            LayerDrawable capas = new LayerDrawable(new Drawable[]{
                    new ColorDrawable(ContextCompat.getColor(activity, fondo)), new ColorDrawable(tinta)});
            capas.setLayerGravity(1, Gravity.BOTTOM);
            capas.setLayerHeight(1, Math.round(TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, 2,
                    activity.getResources().getDisplayMetrics())));
            franja.setBackground(capas);
            franja.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12);
            franja.setTypeface(Typeface.DEFAULT_BOLD);
            franja.setGravity(Gravity.CENTER);

            decor.addView(franja, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, alto, Gravity.TOP));

            // La franja ocupa la barra de estado: el contenido empieza debajo y ya no recibe ese inset
            ViewCompat.setOnApplyWindowInsetsListener(contenido, (v, insets) -> {
                Insets barra = insets.getInsets(WindowInsetsCompat.Type.statusBars());
                franja.setPadding(0, barra.top, 0, 0);
                franja.getLayoutParams().height = barra.top + alto;
                franja.requestLayout();
                v.setPadding(v.getPaddingLeft(), barra.top + alto, v.getPaddingRight(), v.getPaddingBottom());
                return new WindowInsetsCompat.Builder(insets)
                        .setInsets(WindowInsetsCompat.Type.statusBars(),
                                Insets.of(barra.left, 0, barra.right, barra.bottom))
                        .build();
            });
            ViewCompat.requestApplyInsets(contenido);
        }

        @Override public void onActivityCreated(@NonNull Activity activity, @Nullable Bundle estado) {}
        @Override public void onActivityResumed(@NonNull Activity activity) {}
        @Override public void onActivityPaused(@NonNull Activity activity) {}
        @Override public void onActivityStopped(@NonNull Activity activity) {}
        @Override public void onActivitySaveInstanceState(@NonNull Activity activity, @NonNull Bundle estado) {}
        @Override public void onActivityDestroyed(@NonNull Activity activity) {}
    }
}
