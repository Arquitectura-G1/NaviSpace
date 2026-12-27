# NAVI-17 · Prueba del recorrido piloto

Usa Node 24.24.0 y ejecuta desde la raíz. El [README principal](../README.md) explica los archivos locales y el arranque. Usa un proyecto Compose aislado, un puerto libre y secretos de desarrollo externos a Git. No reutilices volúmenes institucionales.

1. Prepara la base y ejecuta Flyway siguiendo el README principal. En una versión con NAVI-11 sigue la sección «Carga local del piloto UCE-FICA» de backend/README.md, incluidas sus variables de conexión y la construcción del JAR.
2. Valida y carga únicamente la muestra de desarrollo autorizada.

   ```powershell
   node data/pilot/uce-fica/validate.mjs
   java '-Dloader.main=ec.navispace.bootstrap.LoadPilotCartography' -cp backend/target/navispace.jar org.springframework.boot.loader.launch.PropertiesLauncher --development data/pilot/uce-fica
   ```

3. Levanta la API con NAVI-11, NAVI-13 y NAVI-15 detrás de Caddy en el mismo entorno. El valor predeterminado de BASE_URL es http://127.0.0.1:8080. Para otro puerto usa el origen completo. BASE_URL tiene prioridad sobre NAVI_BASE_URL.

   ```powershell
   node --test scripts/verify-first-route.test.mjs
   $env:BASE_URL = 'http://127.0.0.1:8080'
   node scripts/verify-first-route.mjs
   ```

La primera ejecución es sintética. La segunda exige un espacio UCE-FICA, edificios, origen y lugar públicos inequívocos. Usa el punto de origen como lugar incorrecto para exigir 422 y luego envía el placeId del laboratorio. Espera ROUTE_FOUND, extremos coherentes y distancia positiva igual a la suma de tramos. El proceso termina con código 1 y un diagnóstico si falta una dependencia. Los datos provisionales pueden no ser navegables. No cambies su verificación para ejecutar la prueba.

Para el escenario desconectado usa exclusivamente una red aislada. Configura NAVI_SYNTHETIC_FIXTURE=1 y NAVI_SYNTHETIC_DESTINATION con el nombre exacto del lugar válido sin conexión. Repite la segunda ejecución y espera HTTP 200 con NO_ROUTE. Conserva salidas y versión probada según el [guion de demostración](../docs/evidence/NAVI-17.md).
