# Backend

`NaviSpaceApplication` es el punto de entrada del monolito. El arranque incluye Spring MVC, JDBC, validación y Actuator. El ejecutable `target/navispace.jar` también permite invocar Flyway mediante `ec.navispace.bootstrap.MigrateDatabase`, que ejecuta `migrate()` y `validate()` con el usuario migrador. El servidor HTTP usa el usuario runtime y tiene apagada la ejecución automática de Flyway.

Con PostgreSQL/PostGIS aprovisionado, usa el perfil `dev` con `spring-boot:run`. La conexión JDBC predeterminada es `jdbc:postgresql://127.0.0.1:5432/navispace?currentSchema=navispace,public`; `NAVI_DB_JDBC_URL` permite cambiar host o puerto. El directorio `../.secrets/runtime/` proporciona `spring.datasource.password`. Spring se enlaza a `127.0.0.1:8081` en ejecución directa.

La prueba con PostGIS requiere un entorno local dedicado ya migrado. El perfil `test` se activa desde la prueba cuando existe `NAVI_TEST_JDBC_URL`. Las demás pruebas se ejecutan con `verify` sin depender de una base operativa.

```powershell
$env:NAVI_TEST_JDBC_URL = 'jdbc:postgresql://127.0.0.1:5432/navispace?currentSchema=navispace,public'
$env:NAVI_TEST_DB_PASSWORD = (Get-Content -Raw ../.secrets/runtime/spring.datasource.password).TrimEnd()
.\mvnw.cmd verify
Remove-Item Env:NAVI_TEST_DB_PASSWORD
Remove-Item Env:NAVI_TEST_JDBC_URL
```

```sh
NAVI_TEST_JDBC_URL='jdbc:postgresql://127.0.0.1:5432/navispace?currentSchema=navispace,public' \
  NAVI_TEST_DB_PASSWORD="$(cat ../.secrets/runtime/spring.datasource.password)" ./mvnw verify
```

`/actuator/health/liveness` refleja el proceso. `/actuator/health/readiness` comprueba además la conexión JDBC. `/actuator/health` informa el estado general. Los tres exponen únicamente el estado agregado.

ArchUnit comprueba la ubicación de clases, los sentidos de dependencia y los ciclos. Las reglas que seleccionan capas sin clases quedan sin cobertura sobre esas capas hasta que aparezcan clases de negocio.

## NAVI-11 · Carga local del piloto UCE-FICA

Flyway crea el catálogo espacial. Carga la muestra de manera explícita después de la migración, desde la raíz del repositorio. Usa un proyecto Compose distinto y un puerto libre para conservar aisladas las pruebas y el volumen de desarrollo habitual. Los comandos usan los archivos de credenciales locales preparados por `deployment/scripts/init-secrets.mjs`.

```powershell
node deployment/scripts/init-secrets.mjs
node data/pilot/uce-fica/validate.mjs
$env:NAVI_DEV_DB_PORT = '55411'
docker compose -p navispace-navi11-local --env-file .env -f deployment/compose.yaml -f deployment/compose.dev.yaml up -d --wait db
$env:NAVI_DB_JDBC_URL = 'jdbc:postgresql://127.0.0.1:55411/navispace'
$env:NAVI_DB_MIGRATOR_PASSWORD_FILE = (Resolve-Path .secrets/db-migrator).Path
Push-Location backend
.\mvnw.cmd package
Pop-Location
java '-Dloader.main=ec.navispace.bootstrap.MigrateDatabase' -cp backend/target/navispace.jar org.springframework.boot.loader.launch.PropertiesLauncher
java '-Dloader.main=ec.navispace.bootstrap.LoadPilotCartography' -cp backend/target/navispace.jar org.springframework.boot.loader.launch.PropertiesLauncher --development data/pilot/uce-fica
```

Repite el último comando para verificar el mismo UUID y los mismos conteos. La carga actualiza las claves del piloto en su espacio y se revierte por completo si un elemento es inválido. Las geometrías omitidas en una revisión se conservan. La cartografía es provisional y sigue pendiente de verificación en campo. El [manifiesto del piloto](../data/pilot/uce-fica/manifest.json) registra fuente, licencia y fechas. El mapa muestra las huellas exteriores y la descripción del espacio incluye la atribución y la fecha. Los puntos y tramos permanecen internos. Como faltan datos interiores autorizados, el piloto se carga sin pisos.

Para consultar el backend de desarrollo con `spring-boot:run`, conserva `NAVI_DB_JDBC_URL` y activa el perfil `dev`. Consulta `GET /api/v1/public/spaces` y utiliza el UUID del espacio `UCE-FICA` en `GET /api/v1/public/spaces/{spaceId}/map`. La ausencia de `floorId` selecciona el exterior. Un UUID de nivel sin geometrías visibles en el espacio produce una colección vacía.

### Referencias de integración para NAVI-13 y NAVI-15

`navigation_point.place_id` enlaza un punto con el lugar al que da acceso, dentro del mismo espacio. En el piloto, `acceso-hidraulica` enlaza con `lab-hidraulica` y `entrada-facultad` identifica el punto de origen. `navigation_segment.from_point_id` y `to_point_id` identifican los extremos del tramo. `segment_mobility.segment_id` enlaza sus condiciones de movilidad, con una condición por `mobility_code`.

Las siguientes consultas sirven para revisar la carga en una base de desarrollo autorizada. Los parámetros son UUID de `JdbcClient`. Resuelve `organization_id` y `space_id` desde el ámbito autorizado antes de ejecutar las consultas.

```sql
SELECT n.id, n.cartographic_key, n.point_role, n.floor_id,
       public.ST_AsGeoJSON(n.location) AS point_geojson,
       p.id AS place_id, p.code AS place_code, p.name AS place_name,
       n.verification_status AS point_verification, p.navigation_enabled AS place_navigation_enabled
FROM navispace.physical_space AS s
JOIN navispace.navigation_point AS n ON n.physical_space_id = s.id
LEFT JOIN navispace.place AS p
  ON p.id = n.place_id AND p.physical_space_id = s.id AND p.organization_id = s.organization_id
WHERE s.organization_id = :organization_id AND s.id = :space_id
ORDER BY n.cartographic_key, n.id;
```

```sql
SELECT e.id, e.cartographic_key, e.from_point_id, e.to_point_id,
       e.direction, e.length_m, e.is_published, e.is_available, e.blocked,
       e.publication_restricted, e.navigation_restricted, e.transitability_verified,
       e.verification_status, e.navigation_enabled,
       m.mobility_code, m.compatibility_status, m.verified_at
FROM navispace.physical_space AS s
JOIN navispace.navigation_segment AS e ON e.physical_space_id = s.id
LEFT JOIN navispace.segment_mobility AS m ON m.segment_id = e.id
WHERE s.organization_id = :organization_id AND s.id = :space_id
ORDER BY e.cartographic_key, e.id, m.mobility_code;
```

These diagnostic queries require an authorized operator. The runtime role cannot query the underlying tables.

### NAVI-15 · Production routing and discovery

Apply Flyway through V4 with the migration launcher above before starting the runtime backend. The runtime user reads the public catalog views and can execute `navispace.navigation_graph(uuid)`. The owner-only helpers apply floor and building visibility. One statement reads a public space and its organization, visible places, selectable points and eligible directed segments. Only the evidence indicator and date accompany the STEP_FREE status. Java selects the access and computes the route in integer millimeters.

POST `/api/v1/public/spaces/{spaceId}/routes/calculate` accepts `originPointId`, `destinationPlaceId` and `mobilityCodes` (empty or containing STEP_FREE). The [HTTP captures](../docs/evidence/NAVI-15.md) include the provisional pilot. It returns 422 because its entrance and destination are unavailable for navigation. A valid disconnected selection returns 200 with NO_ROUTE. An unavailable database returns 503.

**NAVI-13 handoff.** The V3 security-barrier view `navispace.public_selectable_point` supplies required UUIDs `physical_space_id` and `id`, nullable text `name`, required WGS84 doubles `longitude` and `latitude`, and nullable UUIDs `floor_id` and `place_id`. A point must be published, available and unrestricted. Its referenced place, floor, building and space must also be visible.

### NAVI-26 · Public discovery persistence

Run the migration launcher above through V4 before starting the NAVI-13 backend. V4 adds an empty private `navispace.place_category` table and the security-barrier view `navispace.public_search_item`. Existing places keep their map visibility and navigation settings. No category is inferred from a name, indoor/outdoor classification or map metadata. UCE-FICA has no approved category for `lab-hidraulica`, so its search is empty until the institution supplies eligible records.

Under DDD R02 the spatial catalog maintains one explicit classification per place. Both organization and space must match the place through composite foreign keys. Record the authorized institutional directory in `directory_reference`. A category must contain 1–80 characters, include a letter or digit and contain no control characters. New assignments default to PENDING. Only VALIDATED assignments with a validation timestamp are searchable. PENDING and REJECTED assignments have no validation timestamp. When the source or classification changes, the responsible organization must revalidate the assignment. The database records the decision and cannot authenticate the directory itself.

The runtime role gains SELECT only on the new view. It cannot read the source reference, validation record or private tables. The NAVI-13 reader starts at `public_space` and left joins the projection by `physical_space_id`, which distinguishes a hidden space from a public space with zero matches.

| Columns | SQL type | Meaning |
| --- | --- | --- |
| physical_space_id, id, place_id | uuid | Space, result and destination identifiers. PLACE uses the place UUID for both result and destination. |
| kind, name, category | text | PLACE, original institutional name and validated classification. |
| code | text, nullable | Registered place code. |
| floor_id | uuid, nullable | Public floor or null for outdoors. |
| navigable | boolean | Navigation enabled with at least one selectable ACCESS linked to the place on the same floor, including two outdoor null floors. |
| longitude, latitude | double precision, nullable | WGS84 coordinates of the registered point or two nulls. |

V3 supplies inherited visibility. A missing eligible access leaves the result searchable with `navigable=false`. CU02 computes connectivity from an actual origin. Under DDD R03 a future SERVICE row requires a published listing, an available unrestricted service with its own category, an establishment and a public place in the same organization. Its result UUID must identify the service and its destination UUID must identify the linked place. No such source exists in V4, so there are zero SERVICE rows.

V4 shares the private `routing_point` view between search and the graph function. Every selectable point keeps its identity, location and floor. Only ACCESS points carry a destination link into CU02. The public point association stays unchanged. An enabled place without a same-floor access yields 422 for routing. A valid access that cannot be reached from the origin yields 200 with NO_ROUTE.

See [NAVI-26 integration evidence](../docs/evidence/NAVI-26.md) for the isolated PR #7 procedure and captured responses. The endpoints belong to NAVI-13.

### Pruebas de integración espacial

Use only a disposable Compose project with an empty catalog or its own integration fixtures. The example assumes the isolated project, port and credentials from the pilot instructions above. Never mark a shared or persistent database as disposable. Routing tests check the database marker before writing fixtures, use separate organizations and remove their own rows after each test.

```powershell
docker compose -p navispace-navi11-local --env-file .env -f deployment/compose.yaml -f deployment/compose.dev.yaml exec -T db psql -X -v ON_ERROR_STOP=1 -U navispace_admin -d navispace -c "ALTER DATABASE navispace SET navispace.routing_fixture = 'disposable'"
if ($LASTEXITCODE) { throw 'Cannot prepare disposable database' }
$env:NAVI_TEST_JDBC_URL = $env:NAVI_DB_JDBC_URL
$env:NAVI_TEST_DB_PASSWORD = (Get-Content -Raw .secrets/runtime/spring.datasource.password).TrimEnd()
$env:NAVI_TEST_MIGRATOR_PASSWORD_FILE = $env:NAVI_DB_MIGRATOR_PASSWORD_FILE
Push-Location backend
.\mvnw.cmd verify
.\mvnw.cmd dependency:tree
Pop-Location
Remove-Item Env:NAVI_TEST_JDBC_URL, Env:NAVI_TEST_DB_PASSWORD, Env:NAVI_TEST_MIGRATOR_PASSWORD_FILE
```

The Docker CI job requires fresh Surefire reports for PostgisTest (1), PublicCatalogPostgisTest (9), RoutingPostgisTest (9), DiscoveryCatalogPostgisTest (6) and SpatialReaderPostgisTest (6). Any missing, skipped or unsuccessful case fails validation. The discovery fixture uses a separate transaction per test and always rolls back. Testcontainers remains pending under ADR-024. Integration evidence uses real PostgreSQL/PostGIS via Docker Compose.
