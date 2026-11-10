#!/bin/bash
# Suite completa (JVM + instrumentadas contra los emuladores de Firebase) sobre el codigo actual.
# Arranca el AVD wp_pruebas y lo apaga al terminar, junto con Firebase y el daemon de Gradle.
# Uso: bash scripts/suite.sh   (--instrumentadas es interno: lo invoca firebase emulators:exec)
# Registros: build/suite/ (unit.log, connected.log, avd.log, reporte.log)
REPO=$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)
SCRIPT="$REPO/scripts/suite.sh"
S="$REPO/build/suite"
SDK="${ANDROID_HOME:-$HOME/Android/Sdk}"
ADB="$SDK/platform-tools/adb"
EMULATOR="$SDK/emulator/emulator"
ESPERA_PREVIA=60      # espera maxima de la comprobacion previa a las instrumentadas (s)
ESPERA_ARRANQUE=240   # espera maxima para que el AVD termine de arrancar (s)
cd "$REPO" || exit 2
mkdir -p "$S"

# Una pasada de la comprobacion: el dispositivo responde y ambos puertos contestan HTTP desde el AVD.
sonda_avd() {
  local sdk p r
  [ "$(timeout 5 $ADB get-state 2>/dev/null)" = "device" ] || { echo "adb: sin dispositivo"; return 1; }
  sdk=$(timeout 8 $ADB shell getprop ro.build.version.sdk 2>/dev/null | tr -d '\r')
  [[ "$sdk" =~ ^[0-9]+$ ]] || { echo "adb: no responde (sdk='$sdk')"; return 1; }
  for p in 8080 9099; do
    r=$(timeout 10 $ADB shell "(printf 'GET / HTTP/1.0\r\n\r\n'; sleep 2) | toybox nc -w 4 10.0.2.2 $p | head -1" 2>/dev/null | tr -d '\r')
    case "$r" in
      HTTP/*) ;;
      *) echo "AVD -> 10.0.2.2:$p sin respuesta HTTP"; return 1 ;;
    esac
  done
  echo "OK: adb responde (API $sdk), 10.0.2.2:8080 y 10.0.2.2:9099 alcanzables desde el AVD"
}

# Modo interno: corre dentro de emulators:exec, con los emuladores ya levantados.
if [ "$1" = "--instrumentadas" ]; then
  limite=$((SECONDS + ESPERA_PREVIA))
  until sonda_avd; do
    if [ $SECONDS -ge $limite ]; then
      echo "PREFLIGHT_FALLO: sin conexion tras ${ESPERA_PREVIA}s; no se lanzan las instrumentadas"
      exit 3
    fi
    sleep 3
  done
  echo "PREFLIGHT_OK"
  exec sh gradlew connectedDebugAndroidTest --continue
fi

AVD_PID=""; FB_PID=""; CERRADO=""
cerrar() {
  [ -n "$CERRADO" ] && return; CERRADO=1
  echo "=== Apagado"
  if [ -n "$FB_PID" ] && kill -0 "$FB_PID" 2>/dev/null; then
    kill -TERM "$FB_PID" 2>/dev/null
    for _ in $(seq 1 20); do kill -0 "$FB_PID" 2>/dev/null || break; sleep 1; done
  fi
  # emulators:exec los apaga solo; esto cubre una salida a medias.
  pkill -TERM -f 'cloud-firestore-emulator.*\.jar' 2>/dev/null
  sleep 1
  ss -ltn | grep -qE ':(8080|9099) ' && echo "AVISO: 8080 o 9099 siguen ocupados" || echo "Firebase: apagado (8080 y 9099 libres)"
  if [ -n "$AVD_PID" ]; then
    timeout 15 $ADB emu kill >/dev/null 2>&1
    for _ in $(seq 1 30); do kill -0 "$AVD_PID" 2>/dev/null || break; sleep 1; done
    if kill -0 "$AVD_PID" 2>/dev/null; then
      kill -TERM "$AVD_PID" 2>/dev/null; sleep 3
    fi
    kill -0 "$AVD_PID" 2>/dev/null && echo "AVISO: el AVD sigue vivo (PID $AVD_PID)" || echo "AVD: apagado"
  fi
  sh gradlew --stop 2>&1 | tail -3
  echo "=== free -h (final)"; free -h
  ps -eo pid,args | grep '[g]radle.launcher.daemon.bootstrap.GradleDaemon' | sed -E 's/^ *([0-9]+) .*GradleDaemon/\1/' | paste -sd, | sed 's/^./Daemons Gradle restantes: &/'
}
trap cerrar EXIT
trap 'exit 130' INT TERM HUP

echo "=== free -h (inicio)"; free -h
sh gradlew --stop 2>&1 | tail -3

if timeout 5 $ADB devices | grep -qE '^emulator-[0-9]+\s'; then
  echo "SUITE_FALLO: ya hay un emulador encendido; apagalo antes de correr la suite"; exit 2
fi
if ss -ltn | grep -qE ':(8080|9099) '; then
  echo "SUITE_FALLO: 8080 o 9099 ya estan en uso"; exit 2
fi
# Solo el AVD: Gradle instala y corre las pruebas en todo dispositivo conectado, tambien en un
# telefono por USB. Sin otro emulador encendido (comprobado arriba), el AVD es emulator-5554.
export ANDROID_SERIAL=emulator-5554
otros=$(timeout 5 $ADB devices | awk 'NR>1 && $2=="device" && $1!="emulator-5554" {print $1}' | paste -sd, -)
[ -n "$otros" ] && echo "AVISO: dispositivos conectados que la suite no usara: $otros"

$EMULATOR -avd wp_pruebas -no-window -no-audio -no-boot-anim -no-snapshot \
  -gpu swangle_indirect -memory 2048 > $S/avd.log 2>&1 &
AVD_PID=$!
limite=$((SECONDS + ESPERA_ARRANQUE))
until [ "$(timeout 8 $ADB shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = "1" ]; do
  kill -0 "$AVD_PID" 2>/dev/null || { echo "SUITE_FALLO: el AVD termino durante el arranque"; tail -5 $S/avd.log; exit 2; }
  [ $SECONDS -ge $limite ] && { echo "SUITE_FALLO: el AVD no arranco en ${ESPERA_ARRANQUE}s"; exit 2; }
  sleep 3
done
echo "AVD arriba en ${SECONDS}s; RAM vista por Android: $(timeout 8 $ADB shell cat /proc/meminfo | awk '/MemTotal/{printf "%.1f GB",$2/1048576}')"

$ADB logcat -c
rm -rf app/build/outputs/androidTest-results app/build/test-results/testDebugUnitTest
sh gradlew testDebugUnitTest --rerun-tasks > $S/unit.log 2>&1; UNIT=$?; echo "UNIT_EXIT=$UNIT"

firebase emulators:exec --only firestore,auth --project demo-wpfacturacion "bash $SCRIPT --instrumentadas" > $S/connected.log 2>&1 &
FB_PID=$!
wait $FB_PID; CONN=$?; FB_PID=""; echo "CONNECTED_EXIT=$CONN"
grep -E '^(OK: adb|PREFLIGHT_)|sin respuesta HTTP|adb: ' $S/connected.log | cut -c1-120 | sort | uniq -c | sort -rn | head -6

timeout 30 $ADB logcat -d -v raw -s WP_REPORTE:I WP_INVARIANTE:I > $S/reporte.log 2>&1
git rev-parse --short HEAD
python3 -I - <<'RESUMEN'
import collections, glob, xml.etree.ElementTree as ET
for etiqueta, patron in (('JVM', 'app/build/test-results/testDebugUnitTest/*.xml'),
                         ('INSTRUMENTADAS', 'app/build/outputs/androidTest-results/connected/**/*.xml')):
    total, fallos, omitidas, clases = 0, [], [], collections.Counter()
    for xml in glob.glob(patron, recursive=True):
        for caso in ET.parse(xml).getroot().iter('testcase'):
            total += 1
            clase = caso.get('classname', '').split('.')[-1]
            clases[clase] += 1
            if caso.find('failure') is not None or caso.find('error') is not None:
                fallos.append(clase + '.' + caso.get('name'))
            if caso.find('skipped') is not None:
                omitidas.append(clase + '.' + caso.get('name'))
    print(f"{etiqueta}: {total} pruebas, {len(fallos)} fallos, {len(omitidas)} omitidas")
    if etiqueta != 'JVM':
        print('  por clase:', dict(clases))
    for nombre in fallos:
        print('  FALLO', nombre)
    for nombre in omitidas:
        print('  OMITIDA', nombre)
RESUMEN
grep -E "^(INICIO|FIN) " $S/reporte.log | cut -c1-110
grep -E "^Invariante \|" $S/reporte.log | sed 's/.*| //'

[ "$UNIT" -eq 0 ] && [ "$CONN" -eq 0 ]
