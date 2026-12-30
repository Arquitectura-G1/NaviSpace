# NAVI-18 · Navegación en el monolito modular

[HU-V2-01](https://navispace-atlassian-net.atlassian.net/browse/NAVI-18) · BC01 · CU01 y CU02 · 29 de diciembre de 2026

## Qué cambió

El visor sigue leyendo el mapa publicado de Gestión espacial. Para calcular una ruta, el controlador llama a `NavigationQueries`. La aplicación obtiene el grafo mediante su puerto `NavigationGraphRepository`. El adaptador consulta **una sola vez por solicitud** a `SpatialReader.network(spaceId)` de [NAVI-20](https://github.com/Arquitectura-G1/NaviSpace/pull/15). El dominio conserva el algoritmo, los desempates y los costos en milímetros. Solo `bootstrap` ensambla las implementaciones.

`NavigationModuleTest` comprueba las dependencias públicas, el aislamiento de la persistencia y la ausencia de ciclos entre módulos y capas. `SpatialNavigationGraphRepositoryTest` cubre el cierre de un corredor entre consultas, el sentido de paso, la geometría en sentido inverso, la evidencia de movilidad y la diferencia entre un espacio oculto, una red vacía y un lector caído.

## Ejecución local

Se usaron Java 25, Node 24 y PostgreSQL 18.7 con PostGIS en Docker. Para repetir la suite completa, preparar las bases desechables con Flyway V1–V4 según [backend](../../backend/README.md) y [las pruebas de descubrimiento](NAVI-13.md). Activar la marca de prueba de rutas solo en la base desechable. Configurar `NAVI_TEST_JDBC_URL`, `NAVI_TEST_DB_PASSWORD`, `NAVI_TEST_MIGRATOR_PASSWORD_FILE`, `NAVI_DISCOVERY_TEST_URL` y `NAVI_DISCOVERY_HTTP_TEST_URL`. Sin las bases, Maven omite 34 pruebas.

| Directorio | Comando | Resultado |
| --- | --- | --- |
| `backend` | `.\mvnw.cmd --batch-mode --no-transfer-progress verify` | 97 pasaron, 0 omitidas. Incluye 9 de RoutingPostgisTest, 11 del algoritmo, 11 del controlador, 4 del adaptador y 7 reglas de NavigationModuleTest |
| `frontend` | `npm run typecheck`, `npm test`, `npm run build` | Tipos y build correctos, 187 pruebas en 14 archivos |
| Raíz | `node --test scripts/verify-first-route.test.mjs` | 24 pasaron |
| Raíz | `node data/pilot/uce-fica/validate.mjs` | 11 edificios, 7 puntos y 6 tramos provisionales |

## Comparación HTTP con V1

Se iniciaron por separado los JAR de `v1-monolito-capas` (`b1539cc`) y NAVI-18 sobre las mismas bases temporales con el rol de ejecución. Se compararon el estado HTTP, las propiedades y el orden de los elementos de cada respuesta. Se validaron por formato los dos valores que cambian por solicitud, la fecha `calculatedAt` y el identificador `instance` de los errores (URN con UUID v4). El archivo [OpenAPI](../api/openapi.yaml) es idéntico byte a byte. También coinciden los SHA-256 de los tres GeoJSON del piloto.

En una base de prueba independiente se cargaron [NAVI-13](../../backend/src/test/resources/navi-13-lab.sql) y [NAVI-15](../../backend/src/test/resources/navi-15-synthetic.sql). Los números de la tabla son los sufijos de los UUID de esas pruebas. En CU02 el origen es un punto y el destino es un lugar.

| Solicitudes | Resultado en ambas versiones |
| --- | --- |
| Espacios, mapa de TEST-13, puntos, detalle del punto 32 y búsqueda de Hidráulica | Cinco respuestas 200 iguales |
| 31 → 21 | 200 · `ROUTE_FOUND`, tramos 41 y 42, 50 m |
| 31 → 21 con `STEP_FREE` | 200 · `ROUTE_FOUND`, tramos 43 y 44, 60 m |
| Regreso 34 → 22 | 200 · `ROUTE_FOUND`, 60 m |
| 31 → 23 y 34 → 21 | 200 · `NO_ROUTE` y `ALREADY_AT_DESTINATION`, respectivamente |
| 38 → 21, 36 → 21 y 31 → 25 | 422 · `INVALID_ROUTE_SELECTION` |
| 31 → 21 con `OTHER` | 422 · `UNSUPPORTED_MOBILITY_CRITERIA` |

Las 14 comparaciones con datos sintéticos coincidieron.

### Piloto UCE-FICA en Docker

Se repitió la verificación en PostgreSQL 18.7 y PostGIS 3.7.0 con Flyway V1–V4. Para reproducirla, importar una sola vez el [piloto de desarrollo](../../backend/README.md) con `LoadPilotCartography --development data/pilot/uce-fica` en otra base local desechable llamada `navispace`. Ejecutar ambos JAR por separado contra esa misma carga para comparar los mismos UUID. La importación registró 11 edificios, 7 puntos y 6 tramos provisionales.

| Operación bajo `/api/v1/public` | Resultado en V1 y V2 |
| --- | --- |
| `GET /spaces` | 200 · El catálogo incluye UCE-FICA |
| `GET /spaces/{spaceId}/map` | 200 · Coinciden las 11 huellas de edificios con sus geometrías y propiedades |
| `GET /spaces/{spaceId}/navigation-points` | 200 · 0 puntos seleccionables |
| `POST /spaces/{spaceId}/routes/calculate` | 422 · `INVALID_ROUTE_SELECTION` para el punto `entrada-facultad` y el lugar `lab-hidraulica` con `mobilityCodes` vacío |

Coincidieron los 18 casos HTTP, incluidos estos cuatro del piloto. El 422 es el resultado esperado de `RoutingPostgisTest.pilotRemainsProvisional`. La conectividad del archivo no acredita un recorrido real. [NAVI-27](https://navispace-atlassian-net.atlassian.net/browse/NAVI-27) sigue pendiente de verificación en campo.

### Integración remota

La [ejecución de Docker del commit de implementación 6d28b09](https://github.com/Arquitectura-G1/NaviSpace/actions/runs/52657752173/job/162958228678) aplicó las cuatro migraciones y verificó cinco informes de Surefire con 31 pruebas de integración. Pasaron 1 de PostgisTest, 9 de PublicCatalogPostgisTest, 9 de RoutingPostgisTest, 6 de DiscoveryCatalogPostgisTest y 6 de SpatialReaderPostgisTest, sin fallos, errores ni omisiones en ese paso. La ejecución local con las tres bases habilitadas cubrió las 97 pruebas de la suite completa.

## Verificación junto con NAVI-25

En una copia de prueba de V1 se usaron `ModuleBoundaryTest` y `ContractParityTest` de [NAVI-25 en 9e6ca14](https://github.com/Arquitectura-G1/NaviSpace/tree/9e6ca144daf8dc0131be1b16ecf53d88b84189f3/backend/src/test/java/ec/navispace/comparison). La comprobación usa las clases compiladas de V2 y las capturas de ambos JAR. Para reproducirla, apuntar `NAVI_V2_CLASSES` a la ruta absoluta de `backend/target/classes` y `NAVI_PARITY_DIR` a la carpeta de capturas preparada según el comparador. Conservar los originales y normalizar únicamente el UUID validado de `instance` en las copias. El comparador valida y descarta `calculatedAt`.

```powershell
$env:NAVI_V2_ROOT = 'ec.navispace.modules'
$env:NAVI_V2_MODULES = 'navigation:api,spatial:api'
.\mvnw.cmd --batch-mode --no-transfer-progress '-Dtest=ModuleBoundaryTest,ContractParityTest' test
```

Pasaron las cinco pruebas, sin omisiones. Las clases de NAVI-25 permanecen en su propia rama.
