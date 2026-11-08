package com.nexbytes.wpfacturaciondemo.emulador;

import java.io.Closeable;
import java.io.DataInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Puente TCP dentro del teléfono hacia el emulador de Firestore (siempre {@code host:8080}). Para el
 * teléfono, "apagarlo" es lo mismo que apagar el emulador: corta las conexiones abiertas y rechaza
 * las nuevas. Puede apagarse solo al ver el commit de una venta, antes de reenviarlo (la venta no
 * llega) o después (la venta se guarda y la respuesta se pierde). Después del commit también puede
 * quedar "averiado": acepta conexiones pero responde cada petición con un error interno de HTTP/2,
 * que el SDK reporta como INTERNAL, un código que no es de red.
 */
final class PuenteFirestore implements Closeable {

    enum Corte {
        /** No se apaga solo. */
        NINGUNO,
        /** Se apaga sin reenviar el commit: la venta no se guarda. */
        ANTES_DEL_COMMIT,
        /** Reenvía el commit, no devuelve la respuesta y se apaga: la venta queda guardada. */
        DESPUES_DEL_COMMIT,
        /** Como DESPUES_DEL_COMMIT, pero luego responde cada petición con INTERNAL. */
        DESPUES_DEL_COMMIT_Y_ERROR_INTERNO
    }

    /** Tiempo que el emulador tiene para aplicar el commit antes de cortar. */
    private static final long MARGEN_COMMIT_MS = 1500;

    private final ServerSocket servidor;
    private final byte[] marca;
    private final Set<Socket> abiertos = ConcurrentHashMap.newKeySet();
    private volatile Corte corte = Corte.NINGUNO;
    private volatile boolean apagado;
    private volatile boolean averiado;
    private volatile boolean sinRespuestas;
    private volatile CountDownLatch cortado = new CountDownLatch(1);

    /** @param marca texto que solo aparece en el commit que se quiere cortar (un nombre de campo). */
    PuenteFirestore(String marca) throws IOException {
        this.marca = marca.getBytes(StandardCharsets.UTF_8);
        servidor = new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"));
        EntornoEmulador.registrarPuente(servidor.getLocalPort());
        Thread aceptar = new Thread(this::aceptar, "puente-aceptar");
        aceptar.setDaemon(true);
        aceptar.start();
    }

    int puerto() {
        return servidor.getLocalPort();
    }

    /** Se apagará solo en el próximo commit que lleve la marca. */
    void cortarEn(Corte corte) {
        cortado = new CountDownLatch(1);
        this.corte = corte;
    }

    boolean esperarCorte(long segundos) throws InterruptedException {
        return cortado.await(segundos, TimeUnit.SECONDS);
    }

    /** El emulador "vuelve": acepta conexiones nuevas y no corta nada. Las del averiado se cierran. */
    void encender() {
        corte = Corte.NINGUNO;
        sinRespuestas = false;
        averiado = false;
        apagado = false;
        cortarConexiones();
    }

    void apagar() {
        apagado = true;
        cortarConexiones();
    }

    private void averiar() {
        averiado = true;
        cortarConexiones();
    }

    private void cortarConexiones() {
        for (Socket s : abiertos) cerrar(s);
        abiertos.clear();
    }

    @Override
    public void close() {
        apagar();
        cerrar(servidor);
        EntornoEmulador.quitarPuente(servidor.getLocalPort());
    }

    private void aceptar() {
        while (!servidor.isClosed()) {
            Socket cliente;
            try {
                cliente = servidor.accept();
            } catch (IOException e) {
                return;
            }
            if (apagado) {
                cerrar(cliente);
                continue;
            }
            if (averiado) {
                abiertos.add(cliente);
                hilo(() -> responderConErrorInterno(cliente));
                continue;
            }
            try {
                Socket emulador = new Socket(EntornoEmulador.getHost(), EntornoEmulador.PUERTO_FIRESTORE);
                abiertos.add(cliente);
                abiertos.add(emulador);
                hilo(() -> haciaEmulador(cliente, emulador));
                hilo(() -> haciaTelefono(emulador, cliente));
            } catch (IOException e) {
                cerrar(cliente);
            }
        }
    }

    private void haciaEmulador(Socket cliente, Socket emulador) {
        byte[] buffer = new byte[16 * 1024];
        byte[] cola = new byte[0];
        try (InputStream entrada = cliente.getInputStream(); OutputStream salida = emulador.getOutputStream()) {
            int leidos;
            while ((leidos = entrada.read(buffer)) != -1) {
                Corte ahora = corte;
                if (ahora != Corte.NINGUNO) {
                    byte[] ventana = unir(cola, buffer, leidos);
                    if (contiene(ventana, marca)) {
                        corte = Corte.NINGUNO;
                        if (ahora == Corte.ANTES_DEL_COMMIT) {
                            apagar();
                            cortado.countDown();
                            return;
                        }
                        sinRespuestas = true;
                        salida.write(buffer, 0, leidos);
                        salida.flush();
                        hilo(() -> {
                            dormir(MARGEN_COMMIT_MS);
                            if (ahora == Corte.DESPUES_DEL_COMMIT_Y_ERROR_INTERNO) averiar();
                            else apagar();
                            cortado.countDown();
                        });
                        continue;
                    }
                    cola = Arrays.copyOfRange(ventana, Math.max(0, ventana.length - marca.length + 1), ventana.length);
                }
                salida.write(buffer, 0, leidos);
                salida.flush();
            }
        } catch (IOException ignorado) {
            // conexión cortada
        } finally {
            cerrar(cliente);
            cerrar(emulador);
        }
    }

    private void haciaTelefono(Socket emulador, Socket cliente) {
        byte[] buffer = new byte[16 * 1024];
        try (InputStream entrada = emulador.getInputStream(); OutputStream salida = cliente.getOutputStream()) {
            int leidos;
            while ((leidos = entrada.read(buffer)) != -1) {
                if (sinRespuestas) continue;
                salida.write(buffer, 0, leidos);
                salida.flush();
            }
        } catch (IOException ignorado) {
            // conexión cortada
        } finally {
            cerrar(cliente);
            cerrar(emulador);
        }
    }

    /**
     * Servidor HTTP/2 mínimo: acepta la conexión (preámbulo, SETTINGS, PING) y responde cada stream
     * nuevo con RST_STREAM INTERNAL_ERROR, que gRPC traduce a INTERNAL. Nunca envía cabeceras, así
     * que no necesita HPACK.
     */
    private void responderConErrorInterno(Socket cliente) {
        Set<Integer> reseteados = new HashSet<>();
        try (DataInputStream entrada = new DataInputStream(cliente.getInputStream());
             OutputStream salida = cliente.getOutputStream()) {
            entrada.readFully(new byte[24]);
            salida.write(trama(TIPO_SETTINGS, 0, 0, new byte[0]));
            salida.flush();
            byte[] cabecera = new byte[9];
            while (true) {
                entrada.readFully(cabecera);
                int largo = ((cabecera[0] & 0xff) << 16) | ((cabecera[1] & 0xff) << 8) | (cabecera[2] & 0xff);
                int tipo = cabecera[3] & 0xff;
                int banderas = cabecera[4] & 0xff;
                int stream = ((cabecera[5] & 0x7f) << 24) | ((cabecera[6] & 0xff) << 16)
                        | ((cabecera[7] & 0xff) << 8) | (cabecera[8] & 0xff);
                byte[] carga = new byte[largo];
                entrada.readFully(carga);
                if (tipo == TIPO_SETTINGS && (banderas & ACK) == 0) {
                    salida.write(trama(TIPO_SETTINGS, ACK, 0, new byte[0]));
                } else if (tipo == TIPO_PING && (banderas & ACK) == 0) {
                    salida.write(trama(TIPO_PING, ACK, 0, carga));
                } else if (tipo == TIPO_HEADERS && stream != 0 && reseteados.add(stream)) {
                    salida.write(trama(TIPO_RST_STREAM, 0, stream, new byte[]{0, 0, 0, ERROR_INTERNO}));
                }
                salida.flush();
            }
        } catch (IOException ignorado) {
            // el cliente cerró
        } finally {
            cerrar(cliente);
        }
    }

    private static final int TIPO_HEADERS = 0x1;
    private static final int TIPO_RST_STREAM = 0x3;
    private static final int TIPO_SETTINGS = 0x4;
    private static final int TIPO_PING = 0x6;
    private static final int ACK = 0x1;
    private static final byte ERROR_INTERNO = 0x2;

    private static byte[] trama(int tipo, int banderas, int stream, byte[] carga) {
        byte[] t = new byte[9 + carga.length];
        t[0] = (byte) (carga.length >>> 16);
        t[1] = (byte) (carga.length >>> 8);
        t[2] = (byte) carga.length;
        t[3] = (byte) tipo;
        t[4] = (byte) banderas;
        t[5] = (byte) (stream >>> 24);
        t[6] = (byte) (stream >>> 16);
        t[7] = (byte) (stream >>> 8);
        t[8] = (byte) stream;
        System.arraycopy(carga, 0, t, 9, carga.length);
        return t;
    }

    private static byte[] unir(byte[] cola, byte[] buffer, int leidos) {
        byte[] ventana = Arrays.copyOf(cola, cola.length + leidos);
        System.arraycopy(buffer, 0, ventana, cola.length, leidos);
        return ventana;
    }

    private static boolean contiene(byte[] datos, byte[] buscado) {
        for (int i = 0; i + buscado.length <= datos.length; i++) {
            int j = 0;
            while (j < buscado.length && datos[i + j] == buscado[j]) j++;
            if (j == buscado.length) return true;
        }
        return false;
    }

    private static void hilo(Runnable tarea) {
        Thread t = new Thread(tarea, "puente");
        t.setDaemon(true);
        t.start();
    }

    private static void dormir(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private static void cerrar(Closeable c) {
        try {
            c.close();
        } catch (IOException ignorado) {
            // ya cerrado
        }
    }
}
