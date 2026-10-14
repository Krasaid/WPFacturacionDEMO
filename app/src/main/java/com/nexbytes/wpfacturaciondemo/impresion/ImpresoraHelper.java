package com.nexbytes.wpfacturaciondemo.impresion;

import android.annotation.SuppressLint;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothSocket;
import android.content.Context;
import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import com.nexbytes.wpfacturaciondemo.R;
import com.nexbytes.wpfacturaciondemo.admin.ConfiguracionRecibo;
import com.nexbytes.wpfacturaciondemo.util.Config;
import com.nexbytes.wpfacturaciondemo.util.FechaUtils;
import com.nexbytes.wpfacturaciondemo.util.LogoTermicoUtils;
import com.nexbytes.wpfacturaciondemo.vendedor.Venta;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.UUID;

public class ImpresoraHelper {

    public interface ImpresionCallback {
        void onExito();
        void onError(String mensaje);
    }

    private static final UUID UUID_SPP = UUID.fromString("00001101-0000-1000-8000-00805F9B34FB");
    private BluetoothSocket socket;

    @SuppressLint("MissingPermission")
    public void imprimirTicket(Context context, String macImpresora, Venta venta, ConfiguracionRecibo config, ImpresionCallback callback) {
        final Context appContext = context.getApplicationContext();

        if (!PermisosBluetooth.tienePermisoConectar(appContext)) {
            postError(callback, appContext.getString(R.string.permiso_bluetooth_requerido));
            return;
        }

        new Thread(() -> {
            try {
                BluetoothAdapter adapter = BluetoothAdapter.getDefaultAdapter();
                if (adapter == null) {
                    postError(callback, appContext.getString(R.string.bluetooth_no_disponible));
                    return;
                }

                BluetoothDevice device = adapter.getRemoteDevice(macImpresora);
                socket = device.createRfcommSocketToServiceRecord(UUID_SPP);
                socket.connect();

                OutputStream salida = socket.getOutputStream();
                salida.write(construirTicket(venta, config));
                salida.flush();
                Thread.sleep(500);

                cerrarConexion();
                postExito(callback);

            } catch (Exception e) {
                if (Config.DEBUG) Log.e("WP_BT", "Fallo al imprimir", e);
                cerrarConexion();
                postError(callback, "No se pudo imprimir: " + e.getClass().getSimpleName());
            }
        }).start();
    }

    private byte[] construirTicket(Venta venta, ConfiguracionRecibo config) throws IOException {
        if (venta.getItems() == null || venta.getItems().isEmpty()) {
            throw new IOException("El ticket no tiene productos cargados");
        }

        ByteArrayOutputStream buffer = new ByteArrayOutputStream();

        buffer.write(new byte[]{0x1B, 0x40});          // Inicializar impresora
        buffer.write(new byte[]{0x1B, 0x61, 0x01});    // Centrar

        if (config.getLogoBase64() != null && !config.getLogoBase64().isEmpty()) {
            Bitmap logo = LogoTermicoUtils.desdeBase64(config.getLogoBase64());
            if (logo != null) {
                buffer.write(LogoTermicoUtils.aComandoEscPos(logo));
                buffer.write(new byte[]{0x0A});
            }
        }

        buffer.write(new byte[]{0x1B, 0x45, 0x01});    // Negrita ON
        if (config.getCabecera() != null) {
            for (String linea : config.getCabecera().split("\n")) {
                escribirLinea(buffer, linea);
            }
        }
        buffer.write(new byte[]{0x1B, 0x45, 0x00});    // Negrita OFF

        escribirLinea(buffer, "------------------------------");

        buffer.write(new byte[]{0x1B, 0x61, 0x00});    // Alinear izquierda

        double totalDescuentos = 0;
        for (Venta.ItemVenta item : venta.getItems()) {
            escribirLinea(buffer, item.nombreProducto != null ? item.nombreProducto : "");
            if (item.descuentoPorcentaje > 0) {
                escribirLinea(buffer, String.format(Locale.US, "  %d x $%.2f", item.cantidad, item.precioListaUnitario));
                escribirLinea(buffer, String.format(Locale.US, "  Desc. %d%%      -$%.2f", item.descuentoPorcentaje, item.descuentoMonto));
                escribirLinea(buffer, String.format(Locale.US, "  Subtotal      $%.2f", item.subtotal));
                totalDescuentos += item.descuentoMonto;
            } else {
                escribirLinea(buffer, String.format(Locale.US, "  %d x $%.2f      $%.2f", item.cantidad, item.precioVentaUnitario, item.subtotal));
            }
        }

        escribirLinea(buffer, "------------------------------");

        if (totalDescuentos > 0) {
            escribirLinea(buffer, String.format(Locale.US, "AHORRO TOTAL: $%.2f", totalDescuentos));
        }

        buffer.write(new byte[]{0x1B, 0x45, 0x01});    // Negrita ON
        escribirLinea(buffer, String.format(Locale.US, "TOTAL: $%.2f", venta.getTotalTicket()));
        buffer.write(new byte[]{0x1B, 0x45, 0x00});    // Negrita OFF

        if (config.isMostrarVendedor() && venta.getVendedorNombre() != null) {
            escribirLinea(buffer, "Atendio: " + venta.getVendedorNombre());
        }
        if (config.isMostrarCarrito() && venta.getCarritoId() != null) {
            escribirLinea(buffer, "Carrito: " + venta.getCarritoId());
        }

        escribirLinea(buffer, FechaUtils.formatearHora(venta.getTimestamp()));

        if (config.getPiePagina() != null && !config.getPiePagina().trim().isEmpty()) {
            buffer.write(new byte[]{0x0A});
            buffer.write(new byte[]{0x1B, 0x61, 0x01}); // Centrar
            for (String linea : config.getPiePagina().split("\n")) {
                escribirLinea(buffer, linea);
            }
        }

        buffer.write(new byte[]{0x0A, 0x0A, 0x0A});    // Espacio antes del corte
        buffer.write(new byte[]{0x1D, 0x56, 0x00});    // Corte de papel

        return buffer.toByteArray();
    }

    private void escribirLinea(ByteArrayOutputStream buffer, String texto) throws IOException {
        buffer.write((texto + "\n").getBytes(StandardCharsets.UTF_8));
    }

    private void cerrarConexion() {
        try {
            if (socket != null) socket.close();
        } catch (IOException ignored) { }
    }

    private void postExito(ImpresionCallback callback) {
        new Handler(Looper.getMainLooper()).post(callback::onExito);
    }

    private void postError(ImpresionCallback callback, String mensaje) {
        new Handler(Looper.getMainLooper()).post(() -> callback.onError(mensaje));
    }
}