# NAVI-17 · Recorrido de entrada a Hidráulica

Desde la raíz con Node 24.24.0 ejecutar `node --test scripts/verify-first-route.test.mjs`. Los casos controlados, incluido el servidor HTTP local, usan respuestas sintéticas. Ejecutar por separado `node scripts/verify-first-route.mjs` contra la API completa. El origen predeterminado es http://127.0.0.1:8080 y se sustituye con `BASE_URL`, que tiene prioridad sobre `NAVI_BASE_URL`. El archivo de contraste NAVI_PILOT_POINTS apunta por defecto a data/pilot/uce-fica/points.geojson.

## Comprobación HTTP con PostgreSQL y PostGIS

Seguir la sección «Pruebas de integración espacial» del [README del backend](../../backend/README.md) en una base desechable con las migraciones V1 a V4. Ejecutar `mvnw.cmd verify` desde `backend` con las variables de prueba indicadas y comprobar que [RoutingPostgisTest](../../backend/src/test/java/ec/navispace/RoutingPostgisTest.java) se ejecutó sin omisiones.

- `validZeroDistanceAndDisconnectedSelectionsRemainDistinct` usa una red aislada y comprueba HTTP 200 con `NO_ROUTE`, distancia nula y geometría vacía para un destino válido desconectado.
- `foreignHiddenAndInvalidSelectionsDoNotLeakData` comprueba HTTP 422 para selecciones inválidas.

Estas pruebas usan el servidor real con datos de prueba. Para acreditar el recorrido del piloto aún se necesita ejecutar el verificador de extremo a extremo con los datos autorizados.

## Ejecución local del 27 de diciembre

Se ejecutó el verificador contra Spring Boot en un puerto local aleatorio con [NAVI-13 en e59816d](https://github.com/Arquitectura-G1/NaviSpace/commit/e59816d5dfae2799a8a7abcf8dbcaddb94259521) y PostgreSQL/PostGIS con V4 de `develop` en `c25bb8c`. Ver las [instrucciones para repetir el ensayo](../../scripts/README.md). La identificación de lugares, el cálculo y la geometría proceden de la API. Las respuestas siguientes corresponden exclusivamente a la red sintética TEST-17.

```json
{"status":"ROUTE_FOUND","distanceMeters":222.639,"segments":2,"synthetic":true}
{"status":"NO_ROUTE","synthetic":true}
```

Ambos procesos terminaron con código 0. La distancia es la suma de 111,319 y 111,320 metros del ensayo. El caso de selección inválida devolvió 422 en cada ejecución.

En la base separada con UCE-FICA, la API devolvió HTTP 200 sin puntos elegibles ni destinos para Hidraulica. El verificador salió con código 1 y el diagnóstico «Entrada de la facultad: se esperaba una coincidencia, se encontraron 0». La selección no llega al cálculo. No corresponde clasificarla como NO_ROUTE. Quedan pendientes el recorrido con datos autorizados y la grabación de la interfaz.

## Demostración pendiente

1. Consultar espacios y mapa, seleccionar UCE-FICA y comprobar edificios. Contrastar la procedencia y fecha con el manifiesto vigente.
2. Seleccionar Entrada de la facultad y buscar Hidráulica. El verificador recorre páginas, usa el UUID del origen y el placeId del destino. Si la publicación no está autorizada, detener la demo y registrar la dependencia.
3. Enviar el identificador del punto de origen como destino y comprobar que devuelve Problem 422. Con el placeId del laboratorio comprobar ROUTE_FOUND, acceso sur, secuencia, geometría y suma de milímetros. Para este recorrido exterior se espera una línea por tramo con geometría, en orden de recorrido, según [RouteCalculation](../../backend/src/main/java/ec/navispace/application/navigation/RouteCalculation.java). Revisar en pantalla las indicaciones y la distancia estimada. No se afirma distancia de campo.
4. En un entorno aislado preparar un destino publicado y habilitado pero desconectado. Definir NAVI_SYNTHETIC_FIXTURE=1 y NAVI_SYNTHETIC_DESTINATION con su nombre exacto y repetir. Exigir HTTP 200, NO_ROUTE, distancia y acceso nulos y colecciones vacías. Conservar por separado las respuestas de selección inválida. No editar el piloto.
5. Registrar commit, origen HTTP, fecha de datos, salida, captura móvil y de escritorio. Queda pendiente el recorrido real con NAVI-11/13/15 y la interfaz integrada de NAVI-12/14/16. Las pruebas controladas no lo acreditan.
