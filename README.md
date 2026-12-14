# Navi Space

Navi Space es una plataforma web SaaS B2B para navegar, representar espacios físicos en 3D y descubrir lugares y servicios. El Grupo 1 de Arquitectura de Software de la Universidad Central del Ecuador desarrolla el piloto para la UCE. El diseño prevé acceso público para búsqueda y rutas, y acceso autorizado para administración institucional. La IA es complementaria y el cálculo de rutas será independiente de ella.

## Estado de NAVI-3 · IM-01 · I1

Bootstrap verificado en integración continua. El repositorio contiene el código de arranque, la pantalla de inicio, el aprovisionamiento técnico, la configuración de Compose, el contrato OpenAPI normativo y las pruebas iniciales. La compilación, las pruebas, la dockerización real, PostgreSQL/PostGIS, Flyway, las sondas HTTP y Caddy se verificaron en GitHub Actions sobre `ubuntu-24.04`. El arranque integrado no se ejecutó en Windows porque WSL2 está bloqueado por el sistema de mantenimiento; quedan pendientes la aceptación del coordinador y el contraste de las reglas RR y HA. Consulta el [informe de evidencia](docs/evidence/NAVI-3-IM-01.md).

## Arquitectura V1

El backend es un único proyecto Maven que genera un monolito tradicional bajo `ec.navispace`. Presentación llama a aplicación, que depende del dominio. Infraestructura implementa contratos de aplicación y dominio. El dominio es Java independiente de frameworks y persistencia. La entrada es `NaviSpaceApplication`; `bootstrap` se reserva para ensamblaje y configuración. El acceso a datos se hará con `JdbcClient`.

En local, Caddy sirve los archivos compilados del frontend y enruta `/api/v1` al backend. PostgreSQL/PostGIS reside en una red de datos interna. Flyway ejecuta un proceso temporal antes de iniciar el backend. Los endpoints Actuator se consultan directamente en local.

## Requisitos

| Componente | Versión fijada o referencia |
| --- | --- |
| JDK Eclipse Temurin | 25.0.5.1+2 LTS |
| Maven mediante Wrapper | 3.10.3, Wrapper 3.3.4 |
| Spring Boot | 4.1.3 |
| Node.js y npm | 24.24.0 LTS y 11.21.3 |
| React y React DOM | 19.3.0 |
| TypeScript, Vite y Vitest | 6.0.2, 8.4.2 y 5.1.2 |
| React Router y MapLibre GL JS | 7.18.7 y 6.22.0 |
| PostgreSQL y PostGIS | 18.7 y 3.7.0, imagen fijada en Compose |
| Caddy | 2.11.9 Alpine |
| Docker Compose | 5.7.1 usado para validar la configuración |
| Contrato OpenAPI | 3.1.2, revisión 0.1.1 |
| QGIS | 3.44.16 LTR, herramienta externa |

## Instalación en Windows y Linux

- Windows x64. Instala los binarios exactos de Temurin y Node.js y habilita Docker Desktop con contenedores Linux. Comprueba que `JAVA_HOME` apunta al JDK 25 y que `java -version`, `node -v`, `npm.cmd -v`, `docker version` y `docker compose version` reportan las versiones esperadas. Ejecuta `mvnw.cmd` y `npm.cmd` desde PowerShell.
- Linux x64. Instala los tarballs exactos de Temurin y Node.js, Docker Engine y el plugin Compose. Exporta `JAVA_HOME` y añade sus binarios y los de Node a `PATH`. Comprueba las versiones con `java -version`, `node -v`, `npm -v`, `docker version` y `docker compose version`. Usa `./mvnw` y `npm`.

Distribuciones oficiales. [Temurin](https://github.com/adoptium/temurin25-binaries/releases/tag/jdk-25.0.5.1%2B2) · [Node.js](https://nodejs.org/en/blog/release/v24.24.0) · [Docker Compose](https://docs.docker.com/compose/install/) · [QGIS](https://www.qgis.org/download/)

## Arranque mediante Docker Compose

El servicio `edge` usa `frontend/package-lock.json`, ya versionado. Si modificas las dependencias, regenera el lockfile con Node 24.24.0 y npm 11.21.3.

```sh
node deployment/scripts/init-secrets.mjs
docker compose --env-file .env -f deployment/compose.yaml config --quiet
docker compose --env-file .env -f deployment/compose.yaml up --build -d
docker compose --env-file .env -f deployment/compose.yaml ps --all
```

Abre `http://127.0.0.1:8080`. La base y Spring solo quedan accesibles desde Compose con la configuración base. El [manual de despliegue](deployment/README.md) describe las comprobaciones de salud, el diagnóstico local y los secretos.

## Arranque de desarrollo

Inicia PostgreSQL y ejecuta Flyway usando el perfil de puertos locales. Desde la raíz y con los archivos de secretos preparados:

```sh
docker compose --env-file .env -f deployment/compose.yaml -f deployment/compose.dev.yaml up --wait db
docker compose --env-file .env -f deployment/compose.yaml -f deployment/compose.dev.yaml run --rm --build migrate
```

Abre dos terminales. La primera ejecuta Spring en `backend/` y la segunda Vite en `frontend/`.

| Acción | PowerShell | Linux |
| --- | --- | --- |
| Spring Boot | `$env:SPRING_PROFILES_ACTIVE='dev'` y `.\mvnw.cmd spring-boot:run` | `SPRING_PROFILES_ACTIVE=dev ./mvnw spring-boot:run` |
| Vite | `npm.cmd ci` y `npm.cmd run dev` | `npm ci` y `npm run dev` |

Comprueba Vite en `http://127.0.0.1:5173` y Actuator en `http://127.0.0.1:8081/actuator/health`. El perfil `dev` lee el archivo local de runtime desde `../.secrets/runtime/`. Si cambias el puerto publicado de la base, ajusta `NAVI_DB_JDBC_URL` en la terminal de Spring. La IA permanece deshabilitada durante IM-01.

## Comprobaciones

- Backend en `backend/`. Ejecuta `./mvnw verify` y `./mvnw dependency:tree`. En Windows usa `.\mvnw.cmd`.
- Frontend en `frontend/`. Ejecuta `npm ci`, `npm run typecheck`, `npm test` y `npm run build`. En PowerShell usa `npm.cmd`.
- Base y salud. Sigue los comandos del [manual de despliegue](deployment/README.md) y la prueba de integración descrita en el [manual del backend](backend/README.md).

## Errores frecuentes

| Síntoma | Qué revisar |
| --- | --- |
| PowerShell rechaza `npm.ps1` | Usa `npm.cmd`. |
| Maven Wrapper no descarga | Comprueba la salida a Maven Central, el proxy autorizado y la versión de Java. |
| `npm ci` falla con `EBADENGINE` | Usa Node 24.24.0 y npm 11.21.3; el proyecto fija las versiones con `engine-strict`. |
| Compose no conecta al motor | Comprueba que Docker ejecuta contenedores Linux y que `docker info` alcanza al servidor. |
| Flyway falla con un volumen de otra instalación | Verifica la procedencia del volumen, los roles y las versiones instaladas antes de tocar los datos. |
| Liveness responde 200 y readiness 503 | Revisa conectividad JDBC, la contraseña de runtime y el estado de la base. |

## Referencias del proyecto

[Visión](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/491521) · [DDD 1.9](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/819201) · [Arquitectura V1 1.13](https://navispace-atlassian-net.atlassian.net/wiki/spaces/NAVI/pages/589829) · [NAVI-3 en Jira](https://navispace-atlassian-net.atlassian.net/browse/NAVI-3) · [GitHub](https://github.com/Arquitectura-G1/NaviSpace)
