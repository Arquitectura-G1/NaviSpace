# Muestra cartográfica UCE-FICA (NAVI-10)

Datos para la ruta peatonal desde la entrada de la facultad hasta el acceso al Laboratorio de Hidráulica.

**Estado: provisional.** Falta la comprobación en campo.

## Procedencia

- Fuente: OpenStreetMap, consultado con Overpass Turbo.
- Licencia: ODbL 1.0.
- Atribución: © OpenStreetMap contributors.
- Fecha de extracción: 22 de diciembre de 2026.
- Fecha de los datos de OSM (`timestamp` del archivo): 22/12/2026
- Sistema de coordenadas: WGS84, en orden longitud, latitud.

## Archivos

| Archivo | Contenido | Estado |
| --- | --- | --- |
| `buildings.geojson` | Polígonos de los 11 edificios | Listo |
| `points.geojson` | Entrada, cruces y acceso al laboratorio | Listo |
| `edges.geojson` | Tramos peatonales de la ruta | Listo |
| `validate.mjs` | Validador de los tres archivos | Listo |

## Consulta

```
[out:json][timeout:60];
way(id:164105610,415827583,415870518,415868305,415869956,435291996,415680408,435291994)->.parqueaderos;
way(id:415827585,415868304,415867799,415680409,415680170,415680044,415869954,415869955,415680410,415825299,128476371)->.edificios;
(.parqueaderos; .edificios;)->.lugares;
way(around.lugares:20)[highway~"^(footway|path|pedestrian|steps|service|corridor)$"]->.caminos;
node(w.caminos)->.nodos;
node.nodos(-0.19930,-78.50455,-0.19735,-78.50259)->.dentro;
(.nodos; - .dentro;)->.fuera;
way.caminos(bn.fuera)->.salen;
way(around.lugares:60)[amenity=parking]->.todosp;
(.todosp; - .parqueaderos;)->.grises;
way.caminos(around.grises:1)->.sobran;
(.salen; .sobran;)->.quitar;
(.caminos; - .quitar;)->.internos;
(.lugares; .internos;);
out meta geom;
way(id:24360072,31960736);
out meta geom(-0.19800,-78.50455,-0.19735,-78.50220);
```

Resultado: 19 polígonos (11 edificios y 8 parqueaderos) y 30 líneas.

## Inventario de edificios (11)

| ID de OSM | Nombre | Pisos en OSM |
| --- | --- | --- |
| way/415827585 | Aulas A | 4 |
| way/415868304 | Laboratorio de Suelos | Sin dato |
| way/415867799 | Aulas R | 2 |
| way/415680409 | Aulas R y Laboratorio de Computadores | 2 |
| way/415680170 | Comedor Facultad de Ingeniería | Sin dato |
| way/415680044 | Edificio del Laboratorio de Hidráulica | Sin dato |
| way/415869954 | Centro de Excelencia en Transporte Intermodal y Fluvial | Sin dato |
| way/415869955 | Decanato Facultad de Ingeniería, Ciencias Físicas y Matemáticas | Sin dato |
| way/415680410 | Laboratorio de Resistencia de Materiales | Sin dato |
| way/415825299 | Dirección de Tecnologías de la Información y Comunicaciones | Sin dato |
| way/128476371 | Laboratorios de Física | Sin dato |

## Inventario de parqueaderos (8)

| ID de OSM | Acceso en OSM |
| --- | --- |
| way/164105610 | Privado |
| way/415827583 | No marcado como privado |
| way/415870518 | Privado |
| way/415868305 | No marcado como privado |
| way/415869956 | Privado |
| way/435291996 | No marcado como privado |
| way/415680408 | No marcado como privado |
| way/435291994 | Privado |

## Diferencias con la muestra original (NAVI-4)

| Elemento | Muestra original | Esta entrega | Motivo |
| --- | --- | --- | --- |
| Edificios | 11 | 11 en `buildings.geojson` | Se conservan todos con su ID de OSM. |
| Parqueaderos | 8 | 0 en los GeoJSON, 8 en el inventario | No son edificios ni forman parte de la ruta al laboratorio. |
| Caminos | No incluidos | Solo los tramos de la ruta, en `edges.geojson` | Sin caminos no se puede calcular una ruta. |
| Entrada y puerta | No incluidas | Puntos en `points.geojson` | OSM no las tiene registradas; se ubican con comprobación en campo. |
| Alturas | Estimadas en el visor cuando faltaban | Solo datos de OSM; el resto queda sin valor | No se presentan estimaciones como datos verificados. |
| Nombres | Algunos con errores de escritura en OSM (DTIC, Hidráulica, Comedor, Decanato) | Corregidos en `name`; se conserva el ID | Facilita la búsqueda sin perder la procedencia. |

## Validación

Requiere Node.js. Se ejecuta desde la raíz del repositorio:

```
node data/pilot/uce-fica/validate.mjs
```

Resultado: `OK: 11 edificios, 7 puntos y 6 tramos. La entrada llega al acceso.`

Prueba de desconexión, que quita un tramo en memoria y debe fallar:

```
node data/pilot/uce-fica/validate.mjs --quitar-tramo tramo-3
```

Resultado: `ERROR ruta desconectada: la entrada no llega a acceso-hidraulica`

## Comprobación en campo

Observaciones:

- way/415680170: OSM lo registra como «Comedor Facultad de Ingeniería», pero actualmente funciona como una pequeña biblioteca. Falta confirmar el nombre oficial.
- Entre el Laboratorio de Hidráulica y way/415680170 existe un pequeño camino peatonal. En OSM aparece sobre el borde del edificio.
- El Laboratorio de Hidráulica tiene puertas en las fachadas norte y sur. Se usa la sur; su posición exacta es provisional.
- `tramo-6` va de la salida de ese camino a la puerta sur. No está completo en OSM: se trazó según el recorrido habitual.

- Pendiente: recorrido, puerta del laboratorio, gradas y sentido de los tramos.
