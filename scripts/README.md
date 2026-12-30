# NAVI-17 · Prueba del recorrido piloto

Usa Node 24.24.0 y ejecuta desde la raíz. El [README principal](../README.md) explica los archivos locales y el arranque. Usa un proyecto Compose aislado, un puerto libre y secretos de desarrollo externos a Git. No reutilices volúmenes institucionales.

1. Prepara la base y ejecuta Flyway siguiendo el README principal. En una versión con NAVI-11 sigue la sección «Carga local del piloto UCE-FICA» de backend/README.md, incluidas sus variables de conexión y la construcción del JAR.
2. Valida y carga únicamente la muestra de desarrollo autorizada.

   ```powershell
   node data/pilot/uce-fica/validate.mjs
   java '-Dloader.main=ec.navispace.bootstrap.LoadPilotCartography' -cp backend/target/navispace.jar org.springframework.boot.loader.launch.PropertiesLauncher --development data/pilot/uce-fica
   ```

3. Levanta la API con NAVI-11, NAVI-13, NAVI-15 y Flyway V4 de NAVI-26. Mientras se revisa [el PR #7](https://github.com/Arquitectura-G1/NaviSpace/pull/7), ejecuta su backend desde una copia separada y el verificador desde esta rama. El valor predeterminado de BASE_URL es http://127.0.0.1:8080 detrás de Caddy. Para otro puerto usa el origen completo. BASE_URL tiene prioridad sobre NAVI_BASE_URL.

   ```powershell
   node --test scripts/verify-first-route.test.mjs
   $env:BASE_URL = 'http://127.0.0.1:8080'
   node scripts/verify-first-route.mjs
   ```

La primera ejecución es sintética. La segunda exige un espacio UCE-FICA, edificios, origen y lugar públicos inequívocos. Usa el punto de origen como lugar incorrecto para exigir 422 y luego envía el placeId del laboratorio. Espera ROUTE_FOUND, extremos coherentes y distancia positiva igual a la suma de tramos. El proceso termina con código 1 y un diagnóstico si falta una dependencia. Los datos provisionales pueden no ser navegables. No cambies su verificación para ejecutar la prueba.

## Integración HTTP con datos sintéticos

1. En un proyecto de desarrollo aislado, prepara una base vacía llamada `navispace_route_test` con los roles y PostGIS de [la provisión del proyecto](../deployment/database/provisioning/20-navispace.sh). Aplica Flyway V1 a V4 como indica el [README del backend](../backend/README.md). Omite la carga de UCE-FICA en esta base.
2. Ejecuta una sola vez desde la raíz, con el host y puerto de prueba configurados en psql. El SQL exige la base indicada sin organizaciones y crea exclusivamente la red TEST-17 con identificadores generados por PostgreSQL.

   ```powershell
   psql -X -v ON_ERROR_STOP=1 -U navispace_migrator -d navispace_route_test -f scripts/fixtures/route-test.sql
   ```

3. Conecta el backend a esa base con el rol runtime y ajusta BASE_URL a su origen HTTP. En una terminal nueva ejecuta los dos casos. El modo de prueba selecciona TEST-17 y contrasta las coordenadas con `scripts/fixtures/route-points.geojson`. Nunca selecciona UCE-FICA.

   ```powershell
   $env:NAVI_SYNTHETIC_FIXTURE = '1'
   try {
       node scripts/verify-first-route.mjs
       if ($LASTEXITCODE) { throw 'Falló la ruta de prueba' }
       $env:NAVI_SYNTHETIC_DESTINATION = 'Destino aislado'
       node scripts/verify-first-route.mjs
       if ($LASTEXITCODE) { throw 'Falló el caso desconectado' }
   } finally {
       Remove-Item Env:NAVI_SYNTHETIC_DESTINATION, Env:NAVI_SYNTHETIC_FIXTURE -ErrorAction SilentlyContinue
   }
   ```

Se espera `ROUTE_FOUND` con dos tramos, y después HTTP 200 con `NO_ROUTE` sin línea ni distancia. Ambos resultados incluyen `synthetic: true`. Cada caso exige primero HTTP 422 para la selección inválida. Conserva salidas y versión probada según el [guion de demostración](../docs/evidence/NAVI-17.md).
