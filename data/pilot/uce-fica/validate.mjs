// Validador de la muestra UCE-FICA (NAVI-10).
// Uso: node data/pilot/uce-fica/validate.mjs [--quitar-tramo <key>]
import { readFileSync } from 'node:fs';

const errores = [];

// 1. Leer los archivos y comprobar que sean GeoJSON del tipo esperado.
function leer(archivo, tipo) {
  try {
    const datos = JSON.parse(readFileSync(new URL(archivo, import.meta.url), 'utf8'));
    if (datos.type !== 'FeatureCollection') throw new Error('no es una FeatureCollection');
    for (const f of datos.features) {
      if (f.geometry.type !== tipo) errores.push(`${archivo}: ${f.properties.key} no es ${tipo}`);
    }
    return datos.features;
  } catch (error) {
    console.error(`ERROR ${archivo}: ${error.message}`);
    process.exit(1);
  }
}

const edificios = leer('buildings.geojson', 'Polygon');
const puntos = leer('points.geojson', 'Point');
let tramos = leer('edges.geojson', 'LineString');

// Prueba de desconexión: quita un tramo solo en memoria, sin tocar el archivo.
const opcion = process.argv.indexOf('--quitar-tramo');
if (opcion !== -1) {
  const quitar = process.argv[opcion + 1];
  if (!tramos.some((t) => t.properties.key === quitar)) {
    console.error(`ERROR: no existe el tramo "${quitar}"`);
    process.exit(1);
  }
  tramos = tramos.filter((t) => t.properties.key !== quitar);
  console.log(`Prueba: se quitó ${quitar}`);
}

// 2. Coordenadas en orden longitud, latitud y dentro de la zona de la facultad.
for (const f of [...edificios, ...puntos, ...tramos]) {
  const numeros = f.geometry.coordinates.flat(Infinity);
  for (let i = 0; i < numeros.length; i += 2) {
    const [lon, lat] = [numeros[i], numeros[i + 1]];
    if (!(lon > -78.506 && lon < -78.501 && lat > -0.2 && lat < -0.196)) {
      errores.push(`${f.properties.key}: coordenada fuera de la zona (${lon}, ${lat})`);
    }
  }
}

// 3. Claves presentes y únicas en los tres archivos.
const claves = new Set();
for (const f of [...edificios, ...puntos, ...tramos]) {
  const { key } = f.properties;
  if (!key) errores.push('hay un elemento sin key');
  else if (claves.has(key)) errores.push(`key repetida: ${key}`);
  claves.add(key);
}

// 4. Referencias existentes y extremos de cada tramo iguales a sus puntos.
const lugares = new Set(edificios.map((e) => e.properties.key));
const porClave = new Map(puntos.map((p) => [p.properties.key, p]));
for (const { properties: p } of puntos) {
  if (p.placeKey && !lugares.has(p.placeKey)) errores.push(`${p.key}: no existe el lugar ${p.placeKey}`);
}
for (const { properties: t, geometry } of tramos) {
  const extremos = [[t.fromKey, geometry.coordinates.at(0)], [t.toKey, geometry.coordinates.at(-1)]];
  for (const [clave, coordenada] of extremos) {
    const punto = porClave.get(clave);
    if (!punto) errores.push(`${t.key}: no existe el punto ${clave}`);
    else if (String(punto.geometry.coordinates) !== String(coordenada)) errores.push(`${t.key}: no coincide con ${clave}`);
  }
}

// 5. La entrada alcanza el acceso respetando el sentido de los tramos.
const visitados = new Set(['entrada-facultad']);
for (const actual of visitados) {
  for (const { properties: t } of tramos) {
    if (t.fromKey === actual) visitados.add(t.toKey);
    if (t.bidirectional && t.toKey === actual) visitados.add(t.fromKey);
  }
}
if (!visitados.has('acceso-hidraulica')) errores.push('ruta desconectada: la entrada no llega a acceso-hidraulica');

// Resultado
if (errores.length > 0) {
  for (const error of errores) console.error(`ERROR ${error}`);
  process.exit(1);
}
console.log(`OK: ${edificios.length} edificios, ${puntos.length} puntos y ${tramos.length} tramos. La entrada llega al acceso.`);
