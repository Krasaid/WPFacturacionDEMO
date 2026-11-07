#!/usr/bin/env node
// Datos para pruebas manuales en los emuladores de Firebase. BORRA todo lo que haya en ellos.
// Uso, con los emuladores encendidos: node scripts/seed-emulador.mjs
// Ver docs/pruebas-emulador.md. Sin dependencias: solo Node 18 o superior.
//
// Host y proyecto son fijos a propósito: "Bearer owner" solo existe en el emulador.
const PROYECTO = 'demo-wpfacturacion';
const AUTH = 'http://127.0.0.1:9099';
const FIRESTORE = 'http://127.0.0.1:8080';
const DOCS = `${FIRESTORE}/v1/projects/${PROYECTO}/databases/(default)/documents`;
const CABECERAS = { Authorization: 'Bearer owner', 'Content-Type': 'application/json' };
const DOMINIO = '@wpfacturacion.com'; // AuthHelper.DOMINIO_INTERNO
const PIN = '654321';

const CENTRO = 'cart_001';
const MERCADO = 'cart_002';

const USUARIOS = [
  { uid: 'uid-admin', identificador: 'admin', nombre: 'Admin Prueba', rol: 'ADMIN', carrito: null },
  { uid: 'uid-vendedor', identificador: 'vendedor', nombre: 'Vendedor Prueba', rol: 'VENDEDOR', carrito: CENTRO },
];

const CARRITOS = [
  { id: CENTRO, nombre: 'Carrito Centro', vendedores: ['uid-vendedor'] },
  { id: MERCADO, nombre: 'Carrito Mercado', vendedores: [] },
];

// Los pares repetidos cubren cada caso de DetectorDuplicados y de la fusión.
const PRODUCTOS = [
  // Mismo nombre exacto; "01" y "1" son productos distintos
  { id: '01', nombre: 'Cable USB-C 1m', base: 3.5, compra: 2, descuento: 0, bodega: 40 },
  { id: '1', nombre: 'Cable USB-C 1m', base: 3.5, compra: 1.8, descuento: 0, bodega: 15 },
  // Mismo nombre sin acento y en plural, con otro precio
  { id: 'CAR-20', nombre: 'Cargador rápido 20W', base: 8, compra: 5, descuento: 1, bodega: 20 },
  { id: 'CAR-20B', nombre: 'Cargadores Rapidos 20W', base: 8.5, compra: 5, descuento: 1, bodega: 6 },
  // "Posible": una letra de diferencia
  { id: 'AUD-BT', nombre: 'Audífono Bluetooth', base: 12, compra: 7, descuento: 2, bodega: 30 },
  { id: 'AUD-BT2', nombre: 'Audífono Bluetoth', base: 12, compra: 7, descuento: 2, bodega: 5 },
  // Sin parecidos
  { id: 'FUN-A12', nombre: 'Funda Samsung A12', base: 4, compra: 1.5, descuento: 0, bodega: 25 },
  // Sin bodega: solo queda lo que tienen los carritos
  { id: 'PIL-AA', nombre: 'Pilas AA x4', base: 2.25, compra: 1.2, descuento: 0, bodega: 0 },
];

// base: precio congelado distinto del maestro, para que enviar pregunte qué precio queda.
const STOCK = {
  [CENTRO]: [
    { id: '01', cantidad: 10 },
    { id: '1', cantidad: 3 },
    { id: 'CAR-20', cantidad: 5 },
    { id: 'AUD-BT', cantidad: 4 },
    { id: 'PIL-AA', cantidad: 12 },
  ],
  [MERCADO]: [
    { id: '01', cantidad: 4, base: 3 },
    { id: 'CAR-20B', cantidad: 3 },
    { id: 'AUD-BT2', cantidad: 2 },
    { id: 'FUN-A12', cantidad: 6 },
  ],
};

function valor(v) {
  if (v === null) return { nullValue: null };
  if (typeof v === 'string') return { stringValue: v };
  if (typeof v === 'boolean') return { booleanValue: v };
  if (Number.isInteger(v.entero)) return { integerValue: String(v.entero) };
  if (typeof v === 'number') return { doubleValue: v };
  if (v instanceof Date) return { timestampValue: v.toISOString() };
  if (Array.isArray(v)) return { arrayValue: { values: v.map(valor) } };
  throw new Error(`Tipo no soportado: ${v}`);
}

const entero = (n) => ({ entero: n });

async function pedir(metodo, url, cuerpo) {
  const respuesta = await fetch(url, {
    method: metodo,
    headers: CABECERAS,
    body: cuerpo ? JSON.stringify(cuerpo) : undefined,
  });
  if (!respuesta.ok) throw new Error(`${metodo} ${url}: ${respuesta.status} ${await respuesta.text()}`);
}

function crear(ruta, id, datos) {
  const fields = Object.fromEntries(Object.entries(datos).map(([k, v]) => [k, valor(v)]));
  return pedir('POST', `${DOCS}/${ruta}?documentId=${encodeURIComponent(id)}`, { fields });
}

async function texto(url) {
  try {
    return await (await fetch(url)).text();
  } catch {
    return '';
  }
}

async function exigirEmuladores() {
  const auth = await texto(`${AUTH}/`);
  const firestore = await texto(`${FIRESTORE}/`);
  if (!auth.includes('authEmulator') || !firestore.startsWith('Ok')) {
    console.error('Los emuladores no responden. Enciéndelos primero:');
    console.error(`  firebase emulators:start --only firestore,auth --project ${PROYECTO}`);
    process.exit(1);
  }
}

await exigirEmuladores();
await pedir('DELETE', `${FIRESTORE}/emulator/v1/projects/${PROYECTO}/databases/(default)/documents`);
await pedir('DELETE', `${AUTH}/emulator/v1/projects/${PROYECTO}/accounts`);

const ahora = new Date();

for (const u of USUARIOS) {
  await pedir('POST', `${AUTH}/identitytoolkit.googleapis.com/v1/projects/${PROYECTO}/accounts`, {
    localId: u.uid,
    email: u.identificador + DOMINIO,
    password: PIN,
  });
  await crear('usuarios', u.uid, {
    identificador: u.identificador,
    nombre: u.nombre,
    rol: u.rol,
    estado: 'ACTIVO',
    carrito_activo_id: u.carrito,
    creado_en: ahora,
    debe_cambiar_pin: false,
  });
}

for (const c of CARRITOS) {
  await crear('carritos', c.id, {
    nombre: c.nombre,
    estado: 'OPERATIVO',
    vendedores_asignados: c.vendedores,
    creado_en: ahora,
  });
}

const porId = new Map(PRODUCTOS.map((p) => [p.id, p]));

for (const p of PRODUCTOS) {
  await crear('inventario_maestro', p.id, {
    nombre: p.nombre,
    precio_base: p.base,
    precio_compra: p.compra,
    descuento_max: entero(p.descuento),
    stock_almacen: entero(p.bodega),
    activo: true,
  });
}

for (const [carrito, lineas] of Object.entries(STOCK)) {
  for (const l of lineas) {
    const p = porId.get(l.id);
    await crear(`carritos/${carrito}/stock`, l.id, {
      nombre_producto: p.nombre,
      precio_base_congelado: l.base ?? p.base,
      precio_compra_congelado: p.compra,
      cantidad_disponible: entero(l.cantidad),
      descuento_max: entero(p.descuento),
    });
  }
}

console.log(`Listo: ${USUARIOS.length} usuarios, ${CARRITOS.length} carritos, ${PRODUCTOS.length} productos.`);
console.log(`Entrar con admin o vendedor, PIN ${PIN}.`);
