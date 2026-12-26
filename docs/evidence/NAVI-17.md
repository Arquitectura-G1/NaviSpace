# NAVI-17 · Recorrido de entrada a Hidráulica

Desde la raíz con Node 24.24.0 ejecutar `node --test scripts/verify-first-route.test.mjs`. Los casos controlados, incluido el servidor HTTP local, usan respuestas sintéticas. Ejecutar por separado `node scripts/verify-first-route.mjs` contra la API completa. El origen predeterminado es http://127.0.0.1:8080 y se sustituye con NAVI_BASE_URL. El archivo de contraste NAVI_PILOT_POINTS apunta por defecto a data/pilot/uce-fica/points.geojson.

## Demostración pendiente

1. Consultar espacios y mapa, seleccionar UCE-FICA y comprobar edificios. Contrastar la procedencia y fecha con el manifiesto vigente.
2. Seleccionar Entrada de la facultad y buscar Hidráulica. El verificador recorre páginas, usa el UUID del origen y el placeId del destino. Si la publicación no está autorizada, detener la demo y registrar la dependencia.
3. Comprobar que un UUID ajeno a la selección devuelve Problem 422. Con la selección real comprobar ROUTE_FOUND, acceso sur, secuencia, geometría y suma de milímetros. La comprobación del piloto presupone una línea por tramo exterior en orden de recorrido. Confirmar con NAVI-15, pues OpenAPI permite segmentId nulo. Revisar en pantalla las indicaciones y la distancia estimada. No se afirma distancia de campo.
4. En un entorno aislado preparar un destino publicado y habilitado pero desconectado. Definir NAVI_SYNTHETIC_FIXTURE=1 y NAVI_SYNTHETIC_DESTINATION con su nombre exacto y repetir. Exigir HTTP 200, NO_ROUTE, distancia y acceso nulos y colecciones vacías. Conservar por separado las respuestas de selección inválida. No editar el piloto.
5. Registrar commit, origen HTTP, fecha de datos, salida, captura móvil y de escritorio. Queda pendiente el recorrido real con NAVI-11/13/15 y la interfaz integrada de NAVI-12/14/16. Las pruebas controladas no lo acreditan.
