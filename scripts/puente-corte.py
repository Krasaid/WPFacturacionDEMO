"""Puente para probar a mano una venta "sin confirmar" (docs/pruebas-emulador.md).

Escucha en 0.0.0.0:8080, donde la app de debug busca Firestore, y reenvía al emulador real en
127.0.0.1:8081 (firebase.puente.json). Para el teléfono, cerrar este puente es apagar el
emulador; los datos siguen en el emulador real y se pueden revisar.

  python3 scripts/puente-corte.py            reenvía todo (el emulador "encendido")
  python3 scripts/puente-corte.py --cortar   al ver el commit de una venta lo reenvía, descarta la
                                             respuesta y a los 1.5 s cierra todo y termina: la venta
                                             queda guardada y el teléfono no lo sabe.
Solo usa la biblioteca estándar. Nunca apunta a otro sitio que 127.0.0.1:8081.
"""
import socket
import sys
import threading

ESCUCHA = ("0.0.0.0", 8080)
EMULADOR = ("127.0.0.1", 8081)
MARCA = b"resumen_productos"  # campo de ventas/{id}: solo aparece en el commit de crearTicket

cortar = "--cortar" in sys.argv
sin_respuestas = threading.Event()
fin = threading.Event()
abiertos = []


def bombear(origen, destino, hacia_emulador):
    cola = b""
    try:
        while True:
            datos = origen.recv(65536)
            if not datos:
                break
            if hacia_emulador and cortar and not sin_respuestas.is_set():
                if MARCA in cola + datos:
                    print("Commit de la venta visto: reenviado, respuesta descartada", flush=True)
                    sin_respuestas.set()
                    threading.Timer(1.5, fin.set).start()
                cola = (cola + datos)[-len(MARCA):]
            if not hacia_emulador and sin_respuestas.is_set():
                continue
            destino.sendall(datos)
    except OSError:
        pass
    finally:
        for s in (origen, destino):
            try:
                s.close()
            except OSError:
                pass


def main():
    servidor = socket.socket()
    servidor.setsockopt(socket.SOL_SOCKET, socket.SO_REUSEADDR, 1)
    servidor.bind(ESCUCHA)
    servidor.listen(50)
    servidor.settimeout(0.2)
    print("Puente listo" + (" (cortará en el próximo cobro)" if cortar else ""), flush=True)
    while not fin.is_set():
        try:
            cliente, _ = servidor.accept()
        except socket.timeout:
            continue
        try:
            emulador = socket.create_connection(EMULADOR)
        except OSError:
            cliente.close()
            continue
        abiertos.extend([cliente, emulador])
        threading.Thread(target=bombear, args=(cliente, emulador, True), daemon=True).start()
        threading.Thread(target=bombear, args=(emulador, cliente, False), daemon=True).start()
    for s in abiertos + [servidor]:
        try:
            s.close()
        except OSError:
            pass
    print("Puente apagado: para el teléfono, el emulador ya no existe", flush=True)


if __name__ == "__main__":
    main()
