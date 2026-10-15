package com.nexbytes.wpfacturaciondemo.admin;

import android.content.Context;
import android.util.AttributeSet;
import android.view.View;
import android.view.ViewGroup;
import com.nexbytes.wpfacturaciondemo.R;

/** Solo disposicion visual: hasta tres columnas, celdas cuadradas y dimensiones acotadas. */
public class CatalogoGaleriaLayout extends ViewGroup {
    private int columnas = 1, lado, separacion;
    public CatalogoGaleriaLayout(Context context) { super(context); }
    public CatalogoGaleriaLayout(Context context, AttributeSet attrs) { super(context, attrs); }
    public CatalogoGaleriaLayout(Context context, AttributeSet attrs, int style) { super(context, attrs, style); }

    @Override protected void onMeasure(int widthSpec, int heightSpec) {
        int minimo = Math.round(getResources().getDimensionPixelSize(R.dimen.catalogo_ux_foto_min)
                * Math.max(1f, Math.min(1.3f, getResources().getConfiguration().fontScale)));
        int maximo = getResources().getDimensionPixelSize(R.dimen.catalogo_ux_foto_max);
        separacion = getResources().getDimensionPixelSize(R.dimen.catalogo_ux_galeria_gap);
        int ancho = MeasureSpec.getMode(widthSpec) == MeasureSpec.UNSPECIFIED
                ? 3 * maximo + 2 * separacion + getPaddingLeft() + getPaddingRight() : MeasureSpec.getSize(widthSpec);
        int disponible = Math.max(0, ancho - getPaddingLeft() - getPaddingRight());
        columnas = Math.max(1, Math.min(3, (disponible + separacion) / (minimo + separacion)));
        lado = Math.min(maximo, Math.max(0, (disponible - (columnas - 1) * separacion) / columnas));
        int visibles = 0;
        for (int i = 0; i < getChildCount(); i++) {
            View hijo = getChildAt(i);
            if (hijo.getVisibility() == GONE) continue;
            hijo.measure(MeasureSpec.makeMeasureSpec(lado, MeasureSpec.EXACTLY), MeasureSpec.makeMeasureSpec(lado, MeasureSpec.EXACTLY));
            visibles++;
        }
        int filas = (visibles + columnas - 1) / columnas;
        int alto = filas * lado + Math.max(0, filas - 1) * separacion + getPaddingTop() + getPaddingBottom();
        setMeasuredDimension(resolveSize(ancho, widthSpec), resolveSize(alto, heightSpec));
    }
    @Override protected void onLayout(boolean changed, int left, int top, int right, int bottom) {
        int posicion = 0;
        boolean rtl = getLayoutDirection() == LAYOUT_DIRECTION_RTL;
        for (int i = 0; i < getChildCount(); i++) {
            View hijo = getChildAt(i);
            if (hijo.getVisibility() == GONE) continue;
            int columna = posicion % columnas, fila = posicion / columnas;
            int x = rtl ? getWidth() - getPaddingRight() - lado - columna * (lado + separacion)
                    : getPaddingLeft() + columna * (lado + separacion);
            int y = getPaddingTop() + fila * (lado + separacion);
            hijo.layout(x, y, x + lado, y + lado);
            posicion++;
        }
    }
    @Override protected LayoutParams generateDefaultLayoutParams() {
        return new LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT);
    }
}
