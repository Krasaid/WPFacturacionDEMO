package com.nexbytes.wpfacturaciondemo;

import android.content.Context;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.util.TypedValue;
import android.view.ContextThemeWrapper;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.cardview.widget.CardView;
import androidx.core.content.ContextCompat;
import androidx.core.graphics.ColorUtils;
import androidx.recyclerview.widget.RecyclerView;
import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import com.nexbytes.wpfacturaciondemo.admin.InventarioAdapter;
import com.nexbytes.wpfacturaciondemo.corte.FacturaDesgloseAdapter;
import com.nexbytes.wpfacturaciondemo.inventario.ItemStockCarrito;
import com.nexbytes.wpfacturaciondemo.inventario.ProductoInventario;
import com.nexbytes.wpfacturaciondemo.vendedor.ItemTicket;
import com.nexbytes.wpfacturaciondemo.vendedor.StockDisponibleAdapter;
import com.nexbytes.wpfacturaciondemo.vendedor.TicketAdapter;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import org.junit.Test;
import org.junit.runner.RunWith;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Date;
import java.util.List;

import static org.junit.Assert.*;

/** Comprueba presentación con datos locales; no requiere sesión ni escribe en Firestore. */
@RunWith(AndroidJUnit4.class)
public class ThemeRenderingTest {
    private Context themed(boolean dark, int theme) {
        Context app = InstrumentationRegistry.getInstrumentation().getTargetContext();
        Configuration config = new Configuration(app.getResources().getConfiguration());
        config.uiMode = (config.uiMode & ~Configuration.UI_MODE_NIGHT_MASK)
                | (dark ? Configuration.UI_MODE_NIGHT_YES : Configuration.UI_MODE_NIGHT_NO);
        return new ContextThemeWrapper(app.createConfigurationContext(config), theme);
    }

    @Test public void textAndStatusColorsHaveContrastInBothThemes() {
        for (boolean dark : new boolean[]{false, true}) {
            for (int theme : new int[]{R.style.Theme_WPFacturacionDEMO,
                    R.style.Theme_WPFacturacion_NoActionBar}) {
                Context ctx = themed(dark, theme);
                for (int background : new int[]{R.color.fondo_app, R.color.superficie,
                        R.color.fondo_producto_agotado}) {
                    for (int text : new int[]{R.color.negro_texto, R.color.gris_texto_secundario,
                            R.color.rojo_texto, R.color.naranja_advertencia, R.color.verde_ok}) {
                        assertContrast(ctx, text, background);
                    }
                }
                assertContrast(ctx, R.color.verde_ok, R.color.verde_chip_bg);
                assertContrast(ctx, R.color.naranja_advertencia, R.color.advertencia_chip_bg);
                assertContrast(ctx, R.color.white, R.color.rojo_wp);
                assertContrast(ctx, R.color.sobre_primario, R.color.primario_control);
                TypedValue value = new TypedValue();
                assertTrue(ctx.getTheme().resolveAttribute(android.R.attr.textColorPrimary, value, true));
                assertEquals(ContextCompat.getColor(ctx, R.color.negro_texto),
                        ctx.getResources().getColorStateList(value.resourceId, ctx.getTheme()).getDefaultColor());
                assertEquals(!dark, ctx.getResources().getBoolean(R.bool.barra_navegacion_clara));
            }
        }
    }

    private void assertContrast(Context ctx, int text, int background) {
        double ratio = ColorUtils.calculateContrast(ContextCompat.getColor(ctx, text),
                ContextCompat.getColor(ctx, background));
        assertTrue(ctx.getResources().getResourceEntryName(text) + " / "
                + ctx.getResources().getResourceEntryName(background) + ": " + ratio, ratio >= 4.5);
    }

    @Test public void allLayoutsKeepTextAndDimensionsWhenThemeChanges() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            Context light = themed(false, R.style.Theme_WPFacturacion_NoActionBar);
            Context dark = themed(true, R.style.Theme_WPFacturacion_NoActionBar);
            for (Field field : R.layout.class.getFields()) {
                try {
                    int layout = field.getInt(null);
                    View lightView = inflate(light, layout);
                    View darkView = inflate(dark, layout);
                    assertEquals(field.getName(), textSnapshot(lightView), textSnapshot(darkView));
                    int width = View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY);
                    int height = View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY);
                    lightView.measure(width, height);
                    darkView.measure(width, height);
                    assertEquals(field.getName(), lightView.getMeasuredWidth(), darkView.getMeasuredWidth());
                    assertEquals(field.getName(), lightView.getMeasuredHeight(), darkView.getMeasuredHeight());
                    assertEquals(field.getName(), dimensionSnapshot(lightView), dimensionSnapshot(darkView));
                } catch (IllegalAccessException e) {
                    throw new AssertionError(field.getName(), e);
                }
            }
            View preview = inflate(dark, R.layout.fragment_config_recibo);
            TextView receipt = preview.findViewById(R.id.txt_vista_previa);
            assertEquals(Color.BLACK, receipt.getCurrentTextColor());
            assertEquals(ContextCompat.getColor(dark, R.color.papel_recibo),
                    ((ColorDrawable) receipt.getBackground()).getColor());
        });
    }

    private View inflate(Context ctx, int layout) {
        FrameLayout root = new FrameLayout(ctx);
        LayoutInflater.from(ctx).inflate(layout, root, true);
        return root;
    }

    private List<String> textSnapshot(View view) {
        List<String> texts = new ArrayList<>();
        if (view instanceof TextView) {
            TextView text = (TextView) view;
            texts.add(text.getText().toString());
            texts.add(String.valueOf(text.getHint()));
        }
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                texts.addAll(textSnapshot(group.getChildAt(i)));
            }
        }
        return texts;
    }

    private List<Integer> dimensionSnapshot(View view) {
        List<Integer> dimensions = new ArrayList<>();
        dimensions.add(view.getMeasuredWidth());
        dimensions.add(view.getMeasuredHeight());
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                dimensions.addAll(dimensionSnapshot(group.getChildAt(i)));
            }
        }
        return dimensions;
    }

    @Test public void stockTicketsAndCancelledInvoicesKeepDataAndReadableStates() {
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            List<String> lightTicket = null;
            for (boolean dark : new boolean[]{false, true}) {
                Context ctx = themed(dark, R.style.Theme_WPFacturacion_NoActionBar);
                FrameLayout parent = new FrameLayout(ctx);
                ItemTicket ticket = new ItemTicket("APOLO", "Foco Apolo 11 Watts", 10.0, 3, 10);
                ticket.setPrecioVentaUnitario(15.0);
                TicketAdapter tickets = new TicketAdapter(Collections.singletonList(ticket), null);
                View ticketView = bind(tickets, parent).itemView;
                assertEquals(40.5, ticket.getSubtotal(), 0.001);
                if (dark) assertEquals(lightTicket, textSnapshot(ticketView));
                else lightTicket = textSnapshot(ticketView);

                StockDisponibleAdapter stock = new StockDisponibleAdapter(
                        Collections.singletonList(stock(0)), item -> {});
                RecyclerView.ViewHolder row = bind(stock, parent);
                assertFalse(row.itemView.isClickable());
                assertEquals(1f, row.itemView.getAlpha(), 0f);
                assertEquals(ctx.getString(R.string.agotado),
                        ((TextView) row.itemView.findViewById(R.id.txt_stock_disp)).getText().toString());
                assertEquals("Cód. APOLO",
                        ((TextView) row.itemView.findViewById(R.id.txt_codigo_disp)).getText().toString());
                stock.actualizar(Collections.singletonList(stock(8)));
                bindExisting(stock, row);
                assertTrue(row.itemView.isClickable());
                assertEquals(ctx.getString(R.string.formato_stock_disponible, 8L),
                        ((TextView) row.itemView.findViewById(R.id.txt_stock_disp)).getText().toString());

                InventarioAdapter inventory = new InventarioAdapter(
                        Collections.singletonList(product(0)), null);
                RecyclerView.ViewHolder productRow = bind(inventory, parent);
                assertEquals(ContextCompat.getColor(ctx, R.color.fondo_producto_agotado),
                        ((CardView) productRow.itemView).getCardBackgroundColor().getDefaultColor());
                assertTrue(productRow.itemView.findViewById(R.id.btn_menu_producto).isClickable());
                inventory.actualizar(Collections.singletonList(product(5)));
                bindExisting(inventory, productRow);
                assertEquals(ContextCompat.getColor(ctx, R.color.superficie),
                        ((CardView) productRow.itemView).getCardBackgroundColor().getDefaultColor());

                Venta cancelled = new Venta() {
                    @Override public boolean isAnulada() { return true; }
                    @Override public Date getTimestamp() { return new Date(0); }
                    @Override public double getTotalTicket() { return 40.5; }
                };
                View invoice = bind(new FacturaDesgloseAdapter(Collections.singletonList(cancelled)), parent).itemView;
                assertEquals(1f, invoice.getAlpha(), 0f);
                assertEquals(View.VISIBLE, invoice.findViewById(R.id.txt_anulada).getVisibility());
                assertEquals(ctx.getString(R.string.formato_total, 40.5),
                        ((TextView) invoice.findViewById(R.id.txt_total_desglose)).getText().toString());
            }
        });
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private RecyclerView.ViewHolder bind(RecyclerView.Adapter adapter, ViewGroup parent) {
        RecyclerView.ViewHolder holder = adapter.onCreateViewHolder(parent, 0);
        adapter.onBindViewHolder(holder, 0);
        return holder;
    }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private void bindExisting(RecyclerView.Adapter adapter, RecyclerView.ViewHolder holder) {
        adapter.onBindViewHolder(holder, 0);
    }

    private ItemStockCarrito stock(long units) {
        return new ItemStockCarrito() {
            @Override public String getSku() { return "APOLO"; }
            @Override public String getNombreProducto() { return "Foco Apolo 11 Watts"; }
            @Override public long getCantidadDisponible() { return units; }
            @Override public double getPrecioBaseCongelado() { return 10.0; }
        };
    }

    private ProductoInventario product(long units) {
        return new ProductoInventario() {
            @Override public String getNombre() { return "Foco Apolo 11 Watts"; }
            @Override public long getStockAlmacen() { return units; }
            @Override public double getPrecioCompra() { return 5.0; }
            @Override public double getPrecioBase() { return 10.0; }
            @Override public boolean isActivo() { return true; }
        };
    }
}
