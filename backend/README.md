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
